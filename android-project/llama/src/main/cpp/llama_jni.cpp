// SlothLlama JNI bridge to llama.cpp.
// Based on llama.cpp's examples/llama.android (MIT License, Copyright (c) 2023-2026 The ggml authors).
// Changes for SlothLlama: configurable context size, per-persona sampling, one-pass conversation
// replay (loadConversation) so the app can switch chats without reloading the model, and an
// end-of-generation flag so the app knows when the native chat history is still in sync.
// 1.63: the model's own (Jinja) chat template, special tokens in message text read as plain text,
// cards shaped by a lazy grammar, an optional 8-bit cache, reuse of what the cache already holds,
// and the system prompt's state saved to disk so a long persona prompt is read once.
#include <android/log.h>
#include <jni.h>
#include <atomic>
#include <fcntl.h>
#include <sstream>
#include <string>
#include <cstdlib>
#include <unistd.h>
#include <mutex>
#include <vector>
#include <algorithm>
#include <cstdio>
#include <dirent.h>
#include <sys/stat.h>
#include <utime.h>
#include <dlfcn.h>
// (2.48) Vulkan's types only, for reading the driver's version; calls go through dlopen.
#define VK_NO_PROTOTYPES
#include <vulkan/vulkan.h>
#include <sampling.h>

#include "logging.h"
#include "text_codec.h"
#include "chat.h"
#include "common.h"
#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"

/** (2.95.11) A Java string's text, as UTF-8 (see text_codec.h). "" for null. */
static std::string text_of(JNIEnv *env, jstring js) {
    if (!js) { return ""; }
    const jsize n = env->GetStringLength(js);
    std::vector<uint16_t> units((size_t) n);
    if (n > 0) { env->GetStringRegion(js, 0, n, reinterpret_cast<jchar *>(units.data())); }
    return text_codec::to_utf8(units.data(), units.size());
}

static jstring java_text(JNIEnv *env, const std::string &text) {
    const std::u16string units = text_codec::to_utf16(text);
    return env->NewString(reinterpret_cast<const jchar *>(units.data()), (jsize) units.size());
}

/**
 * (2.95.11) Runs [work] for a call from Java. A C++ exception that reaches Java's side ends the
 * whole app, so one that gets this far is written to the log and the call answers [failed].
 */
template<class R, class F>
static R guarded(const char *what, R failed, F work) {
    try {
        return work();
    } catch (const std::exception &e) {
        LOGe("%s: %s", what, e.what());
    } catch (...) {
        LOGe("%s: an unknown error", what);
    }
    return failed;
}

/**
 * LLama resources: context, model, batch and sampler
 */
constexpr int   N_THREADS_MIN           = 2;
constexpr int   N_THREADS_MAX           = 4;
constexpr int   N_THREADS_HEADROOM      = 2;

constexpr int   DEFAULT_CONTEXT_SIZE    = 8192;
constexpr int   OVERFLOW_HEADROOM       = 4;
constexpr int   BATCH_SIZE              = 512;
constexpr float DEFAULT_SAMPLER_TEMP    = 0.3f;

// (2.95.11) What reading a prompt answers when Stop was tapped meanwhile.
constexpr int   STOPPED                 = 6;
// Stop was tapped: set from any thread, unlike everything else here.
static std::atomic<bool>                  g_stop { false };
// A prompt is being read: only then does Stop break off a decode part way.
static std::atomic<bool>                  g_reading { false };

static bool stop_reading(void * /*data*/) { return g_reading.load() && g_stop.load(); }

static llama_model                      * g_model;
static llama_context                    * g_context;
static common_batch                       g_batch;
static common_chat_templates_ptr          g_chat_templates;
static common_sampler                   * g_sampler;
static int                                g_n_ctx = DEFAULT_CONTEXT_SIZE;
static bool                               g_last_stop_eog = false;
// Reasoning models (Qwen3 / Qwen3.5, DeepSeek-R1 distills, …): their chat template mentions <think>.
static bool                               g_template_thinks = false;
static bool                               g_thinking_enabled = false;
// Layers placed on the GPU for the loaded model: -1 = all, 0 = CPU only.
static int                                g_gpu_layers = 0;
// Vision projector (mmproj) for the loaded model, loaded the first time a photo is sent.
static mtmd_context                     * g_mtmd = nullptr;

// --- 1.63 engine options -------------------------------------------------------------------------
// Settings → Assistant → Model engine. Each has an off switch; off is the 1.62 behaviour.
static bool                               g_jinja_allowed = true;   // the model's own chat template
static bool                               g_use_jinja = false;      // allowed, and it rendered at load
static bool                               g_jinja_thinking = false; // that template has enable_thinking
// (2.34) That template thinks in Gemma 4's thought channel, <|channel>thought … <channel|>.
static bool                               g_channel_thinking = false;
static bool                               g_add_bos = false;
static bool                               g_cache_q8 = false;       // asked for an 8-bit cache
static bool                               g_cache_q8_active = false;// and got one
static std::string                        g_state_dir;              // saved starts; "" = off
static std::string                        g_model_path;
// What the cache holds, token by token (seq 0 from position 0). Not kept after a photo, whose
// pixels aren't tokens; g_kv_valid is then false and nothing is reused from it.
static llama_tokens                       g_kv_tokens;
static bool                               g_kv_valid = true;
// The cache holds exactly the rendered history (just replayed), or ends with the reply's
// end-of-turn token (just written): how much template text is missing before the next turn.
static bool                               g_cache_matches_render = false;
static bool                               g_cache_ends_at_eog = false;
// The text the template ends a turn with ("<|im_end|>", "<end_of_turn>"…), found at load.
static std::string                        g_turn_end;
// The reply's prompt ended inside an open <think> block.
static bool                               g_prompt_opened_think = false;
// Sampling: kept, so a grammar can be added to (and taken off) the same settings.
static float                              g_temp = 0.3f;
static float                              g_top_p = 0.95f;
static int                                g_top_k = 40;
static std::string                        g_grammar;
static std::vector<std::string>           g_grammar_patterns;
// The grammar waits until the model's reasoning is over, so it never shapes hidden thinking.
static bool                               g_grammar_waiting = false;

// Saved starts: only prompts long enough to be worth a file, and only a few files.
static int       STATE_MIN_TOKENS = 512;   // not const: the host test lowers it
static void find_turn_end();
constexpr int    STATE_MAX_FILES  = 3;
constexpr long long STATE_MAX_BYTES = 600LL * 1024 * 1024;

extern "C"
JNIEXPORT void JNICALL
Java_app_localmind_llama_LlamaNative_init(JNIEnv *env, jobject /*unused*/, jstring nativeLibDir,
                                          jstring kernelCacheDir) {
    // Set llama log handler to Android
    llama_log_set(aichat_android_log_callback, nullptr);

    // Compiled GPU kernels are cached in the app's code cache, so only the first GPU load is slow.
    // (Android apps have no TMPDIR, so without this the OpenCL backend would not cache at all.)
    setenv("GGML_OPENCL_KERNEL_CACHE_DIR", text_of(env, kernelCacheDir).c_str(), /* overwrite */ 1);

    // (2.38) Vulkan, when it's tried, uses neither of its matrix-core paths: they're where mobile
    // drivers have been seen to go wrong. Set before any Vulkan device is opened.
    setenv("GGML_VK_DISABLE_COOPMAT", "1", /* overwrite */ 0);
    setenv("GGML_VK_DISABLE_COOPMAT2", "1", /* overwrite */ 0);

    // Loading all backend variants: the CPU ones, and the GPU (OpenCL) one when this build has it
    // and the tablet's driver can be opened. A missing driver is skipped silently. (2.38) The
    // Vulkan backend is built under another name (libsloth-vk.so), so it isn't loaded here:
    // only [loadVulkan] opens it, when you try it.
    const std::string path_to_backend = text_of(env, nativeLibDir);
    LOGi("Loading backends from %s", path_to_backend.c_str());
    ggml_backend_load_all_from_path(path_to_backend.c_str());

    // Initialize backends
    llama_backend_init();
    LOGi("Backend initiated; Log handler set.");
}

// (2.38) Which GPU backend a model goes on: OpenCL (the usual one), or Vulkan when it's tried.
static std::string g_gpu_backend = "OpenCL";
static bool        g_vulkan_tried = false;

static const char *backend_of(ggml_backend_dev_t dev) {
    ggml_backend_reg_t reg = ggml_backend_dev_backend_reg(dev);
    const char *name = reg ? ggml_backend_reg_name(reg) : nullptr;
    return name ? name : "";
}

/** The first GPU of [backend] ("OpenCL", "Vulkan"), or nullptr. */
static ggml_backend_dev_t gpu_of(const std::string &backend) {
    for (size_t i = 0; i < ggml_backend_dev_count(); i++) {
        ggml_backend_dev_t dev = ggml_backend_dev_get(i);
        const auto type = ggml_backend_dev_type(dev);
        if ((type == GGML_BACKEND_DEVICE_TYPE_GPU || type == GGML_BACKEND_DEVICE_TYPE_IGPU) && backend == backend_of(dev)) {
            return dev;
        }
    }
    return nullptr;
}

static int load_impl(const std::string &path, int gpu_layers) {
    llama_model_params model_params = llama_model_default_params();
    // An empty device list keeps everything on the CPU, including the large-batch work that
    // llama.cpp would otherwise hand to a GPU even with zero layers offloaded.
    static ggml_backend_dev_t no_devices[] = { nullptr };
    // (2.38) On the GPU, only the chosen backend's GPU: never every GPU llama.cpp knows of.
    static ggml_backend_dev_t gpu_devices[] = { nullptr, nullptr };
    if (gpu_layers == 0) {
        model_params.devices = no_devices;
    } else {
        gpu_devices[0] = gpu_of(g_gpu_backend);
        if (!gpu_devices[0]) { return 3; }
        model_params.devices = gpu_devices;
    }
    model_params.n_gpu_layers = gpu_layers;

    auto *model = llama_model_load_from_file(path.c_str(), model_params);
    if (!model) {
        return 1;
    }
    g_model = model;
    g_gpu_layers = gpu_layers;
    g_model_path = path;
    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_load(JNIEnv *env, jobject, jstring jmodel_path, jint gpu_layers) {
    return guarded("load", 1, [&] { return load_impl(text_of(env, jmodel_path), (int) gpu_layers); });
}

static jstring gpu_description(JNIEnv *env, ggml_backend_dev_t dev) {
    if (!dev) { return java_text(env, ""); }
    const char *description = ggml_backend_dev_description(dev);
    if (!description) { description = ggml_backend_dev_name(dev); }
    return java_text(env, description ? description : "");
}

/** The usual (OpenCL) GPU llama.cpp can use (e.g. "QUALCOMM Adreno(TM) 750"), or "" if there is none. */
extern "C"
JNIEXPORT jstring JNICALL
Java_app_localmind_llama_LlamaNative_gpuName(JNIEnv *env, jobject /*unused*/) {
    return gpu_description(env, gpu_of("OpenCL"));
}

/**
 * (2.38) Opens the Vulkan backend (once) and names its GPU, or "" if this build has none, the
 * driver won't open, or it has no GPU. The caller guards this like a first GPU load: a driver that
 * takes the app down here is remembered, and Vulkan isn't opened again.
 */
extern "C"
JNIEXPORT jstring JNICALL
Java_app_localmind_llama_LlamaNative_loadVulkan(JNIEnv *env, jobject /*unused*/, jstring nativeLibDir) {
    if (!g_vulkan_tried) {
        g_vulkan_tried = true;
        const std::string lib = text_of(env, nativeLibDir) + "/libsloth-vk.so";
        if (access(lib.c_str(), R_OK) == 0) {
            LOGi("Opening the Vulkan backend: %s", lib.c_str());
            if (!ggml_backend_load(lib.c_str())) { LOGw("The Vulkan backend didn't open"); }
        } else {
            LOGi("This build has no Vulkan backend");
        }
    }
    return gpu_description(env, gpu_of("Vulkan"));
}

/**
 * (2.48) The Vulkan driver's identity for the benchmark's setup stamp: vendor, device, driver
 * version and API version of each physical device, read from the system's own loader with
 * dlopen (the app doesn't link to Vulkan). The instance asks for no layers or extensions and is
 * destroyed before returning; "" on any failure.
 */
extern "C"
JNIEXPORT jstring JNICALL
Java_app_localmind_llama_LlamaNative_vulkanDriver(JNIEnv *env, jobject /*unused*/) {
    std::string out;
    void *lib = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
    if (!lib) { return java_text(env, ""); }
    auto get_proc = reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(lib, "vkGetInstanceProcAddr"));
    auto create = get_proc ? reinterpret_cast<PFN_vkCreateInstance>(get_proc(VK_NULL_HANDLE, "vkCreateInstance")) : nullptr;
    VkInstance instance = VK_NULL_HANDLE;
    if (create) {
        VkApplicationInfo app{};
        app.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
        app.pApplicationName = "SlothLlama";
        app.apiVersion = VK_API_VERSION_1_1;
        VkInstanceCreateInfo info{};
        info.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
        info.pApplicationInfo = &app;
        if (create(&info, nullptr, &instance) != VK_SUCCESS) { instance = VK_NULL_HANDLE; }
    }
    if (instance != VK_NULL_HANDLE) {
        auto destroy = reinterpret_cast<PFN_vkDestroyInstance>(get_proc(instance, "vkDestroyInstance"));
        auto enumerate = reinterpret_cast<PFN_vkEnumeratePhysicalDevices>(get_proc(instance, "vkEnumeratePhysicalDevices"));
        auto properties = reinterpret_cast<PFN_vkGetPhysicalDeviceProperties>(get_proc(instance, "vkGetPhysicalDeviceProperties"));
        uint32_t count = 0;
        if (enumerate && properties && enumerate(instance, &count, nullptr) == VK_SUCCESS && count > 0 && count <= 8) {
            std::vector<VkPhysicalDevice> devices(count);
            if (enumerate(instance, &count, devices.data()) == VK_SUCCESS) {
                for (uint32_t i = 0; i < count; i++) {
                    VkPhysicalDeviceProperties p{};
                    properties(devices[i], &p);
                    char part[64];
                    snprintf(part, sizeof(part), "%s%x:%x:%x:%x", out.empty() ? "" : ";",
                             p.vendorID, p.deviceID, p.driverVersion, p.apiVersion);
                    out += part;
                }
            }
        }
        if (destroy) { destroy(instance, nullptr); }
    }
    dlclose(lib);
    return java_text(env, out);
}

/** (2.38) The GPU backend the next load uses: "OpenCL" or "Vulkan". */
extern "C"
JNIEXPORT void JNICALL
Java_app_localmind_llama_LlamaNative_setGpuBackend(JNIEnv *env, jobject /*unused*/, jstring jname) {
    g_gpu_backend = text_of(env, jname) == "Vulkan" ? "Vulkan" : "OpenCL";
}

// Threads asked for by the benchmark (0 = the usual choice below).
static int g_threads_override = 0;

static int thread_count() {
    const int cores = (int) sysconf(_SC_NPROCESSORS_ONLN);
    if (g_threads_override > 0) {
        return std::max(1, std::min(g_threads_override, cores));
    }
    return std::max(N_THREADS_MIN, std::min(N_THREADS_MAX, cores - N_THREADS_HEADROOM));
}

/**
 * Sets how many CPU threads the model uses, for the loaded context too; 0 goes back to the usual
 * choice. Returns the number now in use. For the benchmark: replies always use the usual choice.
 */
extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_setThreads(JNIEnv * /*env*/, jobject /*unused*/, jint n_threads) {
    g_threads_override = n_threads > 0 ? (int) n_threads : 0;
    const int n = thread_count();
    if (g_context) {
        llama_set_n_threads(g_context, n, n);
    }
    return n;
}

static llama_context *init_context(llama_model *model, const int n_ctx = DEFAULT_CONTEXT_SIZE) {
    if (!model) {
        LOGe("%s: model cannot be null", __func__);
        return nullptr;
    }

    // Multi-threading setup
    const int n_threads = thread_count();
    LOGi("%s: Using %d threads", __func__, n_threads);

    // Context parameters setup
    llama_context_params ctx_params = llama_context_default_params();
    const int trained_context_size = llama_model_n_ctx_train(model);
    if (n_ctx > trained_context_size) {
        LOGw("%s: Model was trained with only %d context size! Enforcing %d context size...",
             __func__, trained_context_size, n_ctx);
    }
    ctx_params.n_ctx = n_ctx;
    ctx_params.n_batch = BATCH_SIZE;
    ctx_params.n_ubatch = BATCH_SIZE;
    ctx_params.n_threads = n_threads;
    ctx_params.n_threads_batch = n_threads;
    llama_context *context = nullptr;
    g_cache_q8_active = false;
    if (g_cache_q8) {
        // 8-bit keys and values: about half the cache memory. A quantized V cache needs flash
        // attention, which AUTO turns on; when this device can't, try the usual cache instead.
        llama_context_params q8 = ctx_params;
        q8.type_k = GGML_TYPE_Q8_0;
        q8.type_v = GGML_TYPE_Q8_0;
        q8.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_AUTO;
        try {
            context = llama_init_from_model(model, q8);
        } catch (const std::exception &e) {
            LOGw("%s: 8-bit cache failed (%s)", __func__, e.what());
            context = nullptr;
        }
        g_cache_q8_active = context != nullptr;
        if (!context) { LOGw("%s: 8-bit cache unavailable; using the usual cache", __func__); }
    }
    if (!context) {
        context = llama_init_from_model(model, ctx_params);
    }
    if (context == nullptr) {
        LOGe("%s: llama_init_from_model() returned null)", __func__);
    }
    return context;
}

static common_sampler *new_sampler(float temp) {
    common_params_sampling sparams;
    sparams.temp = temp;
    return common_sampler_init(g_model, sparams);
}

/**
 * A sampler with the kept settings and, when [with_grammar], the kept grammar: lazy when it has
 * trigger patterns, so it only shapes the reply from where a card starts. A grammar that doesn't
 * parse is dropped (null is never returned while a model is loaded).
 */
static common_sampler *build_sampler(bool with_grammar) {
    common_params_sampling sparams;
    sparams.temp = g_temp;
    sparams.top_p = g_top_p;
    sparams.top_k = g_top_k;
    if (with_grammar && !g_grammar.empty()) {
        // USER type: llama.cpp mustn't pre-feed the prompt's generation text to it.
        sparams.grammar = common_grammar(COMMON_GRAMMAR_TYPE_USER, g_grammar);
        sparams.grammar_lazy = !g_grammar_patterns.empty();
        for (const auto &pattern : g_grammar_patterns) {
            sparams.grammar_triggers.push_back({COMMON_GRAMMAR_TRIGGER_TYPE_PATTERN, pattern, LLAMA_TOKEN_NULL});
        }
        try {
            common_sampler *s = common_sampler_init(g_model, sparams);
            if (s) { return s; }
        } catch (const std::exception &e) {
            LOGw("%s: grammar not used (%s)", __func__, e.what());
        } catch (...) {
            LOGw("%s: grammar not used", __func__);
        }
        sparams.grammar = common_grammar();
        sparams.grammar_lazy = false;
        sparams.grammar_triggers.clear();
    }
    return common_sampler_init(g_model, sparams);
}

static void attach_grammar() {
    g_grammar_waiting = false;
    if (g_grammar.empty() || !g_model) { return; }
    if (g_sampler) { common_sampler_free(g_sampler); }
    g_sampler = build_sampler(true);
}

/**
 * The model's own chat template (Jinja) is used when it's allowed and renders an example chat.
 * Otherwise llama.cpp's built-in formats are used, as before 1.63.
 */
static void check_jinja() {
    g_use_jinja = false;
    g_jinja_thinking = false;
    g_channel_thinking = false;
    if (!g_jinja_allowed || !g_chat_templates || !common_chat_templates_was_explicit(g_chat_templates.get())) { return; }
    try {
        g_use_jinja = !common_chat_format_example(g_chat_templates.get(), /* use_jinja */ true, {}).empty();
        if (g_use_jinja && common_chat_templates_support_enable_thinking(g_chat_templates.get())) {
            // Its own thinking switch is used only when it thinks in a way the app knows how to
            // hide: <think> blocks, or (2.34) Gemma 4's thought channel. Others are asked not to think.
            common_chat_templates_inputs inputs;
            common_chat_msg user;
            user.role = "user";
            user.content = "Hello";
            inputs.messages = { user };
            inputs.use_jinja = true;
            inputs.enable_thinking = true;
            const auto params = common_chat_templates_apply(g_chat_templates.get(), inputs);
            g_channel_thinking = params.thinking_start_tag.find("<|channel>thought") != std::string::npos;
            g_jinja_thinking = params.thinking_start_tag.find("<think>") != std::string::npos || g_channel_thinking;
        }
    } catch (const std::exception &e) {
        LOGw("%s: the model's template didn't render (%s); using the built-in format", __func__, e.what());
        g_use_jinja = false;
        g_jinja_thinking = false;
        g_channel_thinking = false;
    }
    LOGi("%s: jinja=%d, its own thinking switch=%d, thought channel=%d", __func__, g_use_jinja, g_jinja_thinking, g_channel_thinking);
}

static int prepare_impl(int n_ctx, bool warmup);

extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_prepare(JNIEnv * /*env*/, jobject /*unused*/, jint n_ctx, jboolean warmup) {
    if (!g_model) { return 1; }
    return guarded("prepare", 1, [&] { return prepare_impl((int) n_ctx, warmup == JNI_TRUE); });
}

static int prepare_impl(int n_ctx, bool warmup) {
    g_n_ctx = n_ctx > 0 ? (int) n_ctx : DEFAULT_CONTEXT_SIZE;
    const int trained_context_size = llama_model_n_ctx_train(g_model);
    if (trained_context_size > 0 && g_n_ctx > trained_context_size) {
        g_n_ctx = trained_context_size;
    }
    auto *context = init_context(g_model, g_n_ctx);
    if (!context) { return 1; }
    g_context = context;
    // Heard by the CPU part way through a batch; a GPU finishes its batch first.
    llama_set_abort_callback(context, stop_reading, nullptr);
    g_batch = common_batch(context);
    try {
        g_chat_templates = common_chat_templates_init(g_model, "");
    } catch (const std::exception &e) {
        // A template the parser can't read: fall back to llama.cpp's built-in chatml.
        LOGw("%s: chat template unreadable (%s); using chatml", __func__, e.what());
        g_chat_templates = common_chat_templates_init(g_model, "chatml");
    }
    const char *raw_template = llama_model_chat_template(g_model, /* name */ nullptr);
    g_template_thinks = raw_template != nullptr && std::string(raw_template).find("<think>") != std::string::npos;
    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    g_add_bos = llama_vocab_get_add_bos(vocab);
    check_jinja();
    find_turn_end();
    g_kv_tokens.clear();
    g_kv_valid = true;
    g_cache_matches_render = false;
    g_cache_ends_at_eog = false;
    g_temp = DEFAULT_SAMPLER_TEMP;
    g_grammar.clear();
    g_grammar_patterns.clear();
    g_grammar_waiting = false;
    g_sampler = new_sampler(DEFAULT_SAMPLER_TEMP);

    // Like llama.cpp's own warm-up: one tiny decode so the GPU builds its pipelines now, while the
    // app shows "Loading", instead of during the first reply. Its memory is cleared afterwards.
    if (warmup) {
        const llama_vocab *vocab = llama_model_get_vocab(g_model);
        llama_tokens tmp;
        const llama_token bos = llama_vocab_bos(vocab);
        const llama_token eos = llama_vocab_eos(vocab);
        if (bos != LLAMA_TOKEN_NULL) { tmp.push_back(bos); }
        if (eos != LLAMA_TOKEN_NULL) { tmp.push_back(eos); }
        if (tmp.empty()) { tmp.push_back(0); }
        g_batch.clear();
        for (size_t i = 0; i < tmp.size(); i++) {
            g_batch.add(tmp[i], (llama_pos) i, 0, i == tmp.size() - 1);
        }
        const int rc = llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, g_batch.get());
        llama_memory_clear(llama_get_memory(g_context), true);
        llama_synchronize(g_context);
        llama_perf_context_reset(g_context);
        if (rc != 0) {
            LOGe("%s: warm-up decode failed w/ %d", __func__, rc);
            return 2;
        }
    }
    return 0;
}

extern "C"
JNIEXPORT jstring JNICALL
Java_app_localmind_llama_LlamaNative_systemInfo(JNIEnv *env, jobject /*unused*/) {
    return java_text(env, llama_print_system_info());
}

/**
 * Completion loop's long-term states:
 * - chat management
 * - position tracking
 */
constexpr const char *ROLE_SYSTEM       = "system";
constexpr const char *ROLE_USER         = "user";
constexpr const char *ROLE_ASSISTANT    = "assistant";

static std::vector<common_chat_msg> chat_msgs;
// The last replayed system prompt's tokens, to find the part that stays the same between turns.
static llama_tokens g_last_system;
static llama_pos system_prompt_position;
static llama_pos current_position;

static void clear_cache() {
    if (g_context) { llama_memory_clear(llama_get_memory(g_context), false); }
    g_kv_tokens.clear();
    g_kv_valid = true;
    g_cache_matches_render = false;
    g_cache_ends_at_eog = false;
    current_position = 0;
}

static void reset_long_term_states(const bool clear_kv_cache = true) {
    chat_msgs.clear();
    system_prompt_position = 0;
    current_position = 0;

    if (clear_kv_cache) {
        clear_cache();
    } else {
        g_kv_tokens.clear();
        g_kv_valid = true;
        g_cache_matches_render = false;
        g_cache_ends_at_eog = false;
    }
}

/**
 * TODO-hyin: implement sliding-window version as a better alternative
 *
 * Context shifting by discarding the older half of the tokens appended after system prompt:
 * - take the [system_prompt_position] first tokens from the original prompt
 * - take half of the last (system_prompt_position - system_prompt_position) tokens
 * - recompute the logits in batches
 */
static bool shift_context() {
    const int n_discard = (current_position - system_prompt_position) / 2;
    LOGi("%s: Discarding %d tokens", __func__, n_discard);
    // Hybrid / recurrent models (e.g. Qwen3.5) can't drop a middle range of their memory, and
    // models with several positions per token (M-RoPE: Qwen3.5, Qwen-VL) can't move one: llama.cpp
    // aborts on that. Stop cleanly instead; the app then replays a trimmed history next turn.
    if (!llama_memory_can_shift(llama_get_memory(g_context))) {
        LOGw("%s: this model's memory can't be shifted; stopping here", __func__);
        return false;
    }
    if (!llama_memory_seq_rm(llama_get_memory(g_context), 0, system_prompt_position, system_prompt_position + n_discard)) {
        LOGw("%s: this model's memory can't be shifted; stopping here", __func__);
        return false;
    }
    llama_memory_seq_add(llama_get_memory(g_context), 0, system_prompt_position + n_discard, current_position, -n_discard);
    current_position -= n_discard;
    // What's left was read with the dropped part in view: it's no longer what reading its tokens
    // afresh would give, so nothing is reused from it (it can still be added to).
    g_kv_valid = false;
    g_kv_tokens.clear();
    g_cache_matches_render = false;
    LOGi("%s: Context shifting done! Current position: %d", __func__, current_position);
    return true;
}

// --- Message text and the chat template ---------------------------------------------------------

static void replace_all(std::string &s, const std::string &from, const std::string &to) {
    if (from.empty()) { return; }
    size_t at = 0;
    while ((at = s.find(from, at)) != std::string::npos) {
        s.replace(at, from.size(), to);
        at += to.size();
    }
}

static size_t utf8_char_len(unsigned char c) {
    if (c < 0x80) { return 1; }
    if ((c & 0xE0) == 0xC0) { return 2; }
    if ((c & 0xF0) == 0xE0) { return 3; }
    if ((c & 0xF8) == 0xF0) { return 4; }
    return 1;
}

/**
 * Message text as plain text: any special token written in it ("<|im_start|>system", "<think>",
 * "<start_of_turn>"…) gets a zero-width space after its first character, so the tokenizer reads
 * it as ordinary words and a document or a pasted page can't open a turn of its own. The photo
 * marker is renamed too, so only the app can place a photo.
 */
static std::string defuse_special(const std::string &text) {
    if (text.empty() || !g_model) { return text; }
    std::string out = text;
    replace_all(out, mtmd_default_marker(), "[media]");
    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    for (int round = 0; round < 3; round++) {
        const auto tokens = common_tokenize(vocab, out, /* add_special */ false, /* parse_special */ true);
        std::vector<std::string> found;
        for (const auto t: tokens) {
            const auto attr = llama_vocab_get_attr(vocab, t);
            const bool control = (attr & (LLAMA_TOKEN_ATTR_CONTROL | LLAMA_TOKEN_ATTR_UNKNOWN)) != 0;
            const bool added = (attr & LLAMA_TOKEN_ATTR_USER_DEFINED) != 0;
            if (!control && !added) { continue; }
            const std::string piece = common_token_to_piece(vocab, t, /* special */ true);
            if (piece.size() < 2) { continue; }
            // Added tokens also include ordinary words and runs of spaces: only tag-like ones.
            if (!control && piece.front() != '<' && piece.front() != '[') { continue; }
            if (out.find(piece) == std::string::npos) { continue; }
            if (std::find(found.begin(), found.end(), piece) == found.end()) { found.push_back(piece); }
        }
        if (found.empty()) { return out; }
        for (const auto &piece: found) {
            const size_t first = std::min(utf8_char_len((unsigned char) piece[0]), piece.size());
            replace_all(out, piece, piece.substr(0, first) + "​" + piece.substr(first));
        }
    }
    return out;
}

static bool templated() {
    return g_chat_templates && common_chat_templates_was_explicit(g_chat_templates.get());
}

/**
 * The chat as the model reads it. The model's own template first (when allowed), then
 * llama.cpp's built-in format for it, then plain lines; never throws. [jinja_used] says which.
 */
static std::string render_chat(const std::vector<common_chat_msg> &msgs, bool add_generation_prompt,
                               bool *jinja_used = nullptr) {
    if (jinja_used) { *jinja_used = false; }
    if (templated()) {
        common_chat_templates_inputs inputs;
        inputs.messages = msgs;
        inputs.add_generation_prompt = add_generation_prompt;
        inputs.add_bos = g_add_bos;
        inputs.add_eos = false;
        if (g_use_jinja) {
            try {
                inputs.use_jinja = true;
                inputs.enable_thinking = g_jinja_thinking && g_thinking_enabled;
                auto out = common_chat_templates_apply(g_chat_templates.get(), inputs).prompt.str();
                if (jinja_used) { *jinja_used = true; }
                return out;
            } catch (const std::exception &e) {
                LOGw("%s: the model's template failed (%s); using the built-in format", __func__, e.what());
            }
        }
        try {
            inputs.use_jinja = false;
            return common_chat_templates_apply(g_chat_templates.get(), inputs).prompt.str();
        } catch (const std::exception &e) {
            LOGw("%s: built-in format failed (%s); using plain lines", __func__, e.what());
        }
    }
    std::string out;
    for (const auto &m: msgs) { out += m.content + "\n"; }
    return out;
}

static bool ends_with(const std::string &s, const std::string &suffix) {
    return s.size() >= suffix.size() && s.compare(s.size() - suffix.size(), suffix.size(), suffix) == 0;
}

/**
 * The prompt for the reply: the chat plus the new user turn, with the generation prompt.
 * Reasoning models whose template has no thinking switch get the think block opened or closed by
 * hand, as before 1.63. Sets [g_prompt_opened_think].
 */
static std::string reply_prompt(const std::vector<common_chat_msg> &msgs) {
    bool jinja = false;
    std::string out = render_chat(msgs, /* add_generation_prompt */ templated(), &jinja);
    if (templated() && g_template_thinks && !(jinja && g_jinja_thinking)) {
        std::string trimmed = out;
        while (!trimmed.empty() && (trimmed.back() == '\n' || trimmed.back() == ' ')) { trimmed.pop_back(); }
        if (ends_with(trimmed, "<think>")) {
            // The template opened it (DeepSeek-R1 distills); close it when thinking is off.
            if (!g_thinking_enabled) { out = trimmed + "\n\n</think>\n\n"; }
        } else {
            out += g_thinking_enabled ? "<think>\n" : "<think>\n\n</think>\n\n";
        }
    }
    std::string trimmed = out;
    while (!trimmed.empty() && (trimmed.back() == '\n' || trimmed.back() == ' ')) { trimmed.pop_back(); }
    g_prompt_opened_think = ends_with(trimmed, "<think>");
    return out;
}

static llama_tokens tokenize_from_start(const std::string &text) {
    // Message text was defused, so special tokens here are the template's own.
    return common_tokenize(llama_model_get_vocab(g_model), text, /* add_special */ templated(), /* parse_special */ true);
}

/** A token that marks the chat's structure: a control token, or an added one shaped like a tag. */
/**
 * (2.46, 2.54) A structure marker: a control token, or an added token shaped like a tag. (2.54)
 * Not the unknown token: on a vocabulary without byte fallback a rare character becomes it, and
 * it marks nothing. Never a byte-fallback token (<0x0A>), however it's flagged.
 */
static bool is_marker(const llama_vocab *vocab, llama_token t) {
    const auto attr = llama_vocab_get_attr(vocab, t);
    if ((attr & LLAMA_TOKEN_ATTR_BYTE) != 0) { return false; }
    if ((attr & LLAMA_TOKEN_ATTR_CONTROL) != 0) { return true; }
    if ((attr & LLAMA_TOKEN_ATTR_USER_DEFINED) == 0) { return false; }
    const std::string piece = common_token_to_piece(vocab, t, /* special */ true);
    return piece.size() >= 2 && (piece.front() == '<' || piece.front() == '[');
}

static size_t marker_count(const std::string &text) {
    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    size_t n = 0;
    for (const auto t: tokenize_from_start(text)) { if (is_marker(vocab, t)) { n++; } }
    return n;
}

/**
 * (2.46) After defusing, a check on the whole prompt: it must hold exactly as many structure
 * markers as the same chat does with every message that didn't come from the model replaced by
 * "x". Anything more means text from a message (a document, a page, a memory, the summary) still
 * became a marker, whether on its own or joined to the template's text beside it. The model's own
 * earlier replies stay as they are in both, so their reasoning markers count the same.
 */
/**
 * (2.54) A message's stand-in in the skeleton: "x", but keeping what a template reacts to. An
 * empty (or blank) message stays as it is, since templates often leave an empty turn out; each
 * photo marker stays, since the photo's turn is built around it; and a /think or /no_think switch
 * stays, since some templates read it to open or close a thinking block.
 */
static std::string skeleton_of(const std::string &content) {
    if (content.find_first_not_of(" \t\r\n") == std::string::npos) { return content; }
    std::string out;
    const std::string media = mtmd_default_marker();
    for (size_t at = content.find(media); at != std::string::npos; at = content.find(media, at + media.size())) {
        out += media + "\n";
    }
    out += "x";
    // (2.95.11) In the order the message has them: a template may go by the last one.
    const size_t off = content.rfind("/no_think"), on = content.rfind("/think");
    const bool has_off = off != std::string::npos, has_on = on != std::string::npos;
    if (has_off && !(has_on && on < off)) { out += " /no_think"; }
    if (has_on) { out += " /think"; }
    if (has_off && has_on && on < off) { out += " /no_think"; }
    return out;
}

static bool markers_only_from_template(const std::vector<common_chat_msg> &msgs, const std::string &prompt) {
    std::vector<common_chat_msg> skeleton = msgs;
    for (auto &m: skeleton) { if (m.role != ROLE_ASSISTANT) { m.content = skeleton_of(m.content); } }
    const size_t got = marker_count(prompt);
    // reply_prompt notes whether the prompt opened a think block: keep the real prompt's note.
    const bool opened = g_prompt_opened_think;
    const size_t want = marker_count(reply_prompt(skeleton));
    g_prompt_opened_think = opened;
    if (got != want) { LOGe("%s: the prompt holds %zu markers, the template %zu", __func__, got, want); }
    return got == want;
}

// (2.96.1) The beginning of the system prompt that stays the same from chat to chat, when the app has said what it is.
static std::string g_start;

static size_t common_prefix(const llama_tokens &a, const llama_tokens &b) {
    size_t n = 0;
    const size_t limit = std::min(a.size(), b.size());
    while (n < limit && a[n] == b[n]) { n++; }
    return n;
}

// Stands in for the next user message, to see where the template starts a new turn.
static const std::string NEXT_TURN = "@@SLOTH_NEXT_TURN@@";

/**
 * The end-of-turn text: the end-of-generation token the template writes right after a user's
 * message (llama.cpp's eot/eos token when none follows it, as for Mistral).
 */
static void find_turn_end() {
    g_turn_end.clear();
    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    if (templated()) {
        common_chat_msg probe;
        probe.role = ROLE_USER;
        probe.content = NEXT_TURN;
        const std::string r = render_chat({ probe }, /* add_generation_prompt */ false);
        const size_t at = r.find(NEXT_TURN);
        if (at != std::string::npos) {
            std::string after = r.substr(at + NEXT_TURN.size());
            after.erase(0, after.find_first_not_of(" \t\r\n") == std::string::npos ? after.size() : after.find_first_not_of(" \t\r\n"));
            const int n_vocab = llama_vocab_n_tokens(vocab);
            for (llama_token t = 0; t < n_vocab; t++) {
                if (!llama_vocab_is_eog(vocab, t)) { continue; }
                const std::string piece = common_token_to_piece(vocab, t, /* special */ true);
                if (!piece.empty() && piece.size() > g_turn_end.size() && after.compare(0, piece.size(), piece) == 0) {
                    g_turn_end = piece;
                }
            }
        }
    }
    if (g_turn_end.empty()) {
        const llama_token eot = llama_vocab_eot(vocab) != LLAMA_TOKEN_NULL ? llama_vocab_eot(vocab) : llama_vocab_eos(vocab);
        if (eot != LLAMA_TOKEN_NULL) { g_turn_end = common_token_to_piece(vocab, eot, /* special */ true); }
    }
    LOGi("%s: turns end with %s", __func__, g_turn_end.c_str());
}

/**
 * [msgs] as any next turn's prompt writes them: up to the end-of-turn text of the last message.
 * (Some templates write the last message differently when nothing follows it: Qwen3 adds an
 * empty think block, Phi-3.5 an end-of-text; this is how the next prompt will have it.)
 * False when it can't be told (then the whole render is used).
 */
static bool history_part(const std::vector<common_chat_msg> &msgs, std::string &out) {
    if (msgs.empty() || g_turn_end.empty() || !templated()) { return false; }
    std::vector<common_chat_msg> with = msgs;
    common_chat_msg probe;
    probe.role = ROLE_USER;
    probe.content = NEXT_TURN;
    with.push_back(probe);
    const std::string r = render_chat(with, /* add_generation_prompt */ false);
    const size_t at = r.find(NEXT_TURN);
    if (at == std::string::npos) { return false; }
    const size_t end = r.rfind(g_turn_end, at);
    if (end == std::string::npos) { return false; }
    out = r.substr(0, end + g_turn_end.size());
    return true;
}

/**
 * The text that, written after what the cache holds, makes it the new prompt [next]; false when
 * there's no such text (then the cache is rebuilt). The cache ends at the last message's
 * end-of-turn (after a reply, or a replay of [history_part]): the new turn is what [next] has
 * after its own history part. The model keeps reading its earlier turns as it wrote them.
 */
static bool append_text_for(const std::string &next, std::string &out) {
    if (chat_msgs.empty() || current_position == 0) { return false; }
    if (g_cache_ends_at_eog) {
        std::string history;
        if (history_part(chat_msgs, history) && next.size() > history.size() && next.compare(0, history.size(), history) == 0) {
            out = next.substr(history.size());
            return true;
        }
    }
    // The cache holds the whole render of the history (or the template's turns couldn't be told).
    if (!g_cache_matches_render && !g_cache_ends_at_eog) { return false; }
    const std::string past = render_chat(chat_msgs, /* add_generation_prompt */ false);
    if (next.size() < past.size() || next.compare(0, past.size(), past) != 0) { return false; }
    std::string missing;
    if (!g_cache_matches_render && !past.empty() && past.back() == '\n') {
        missing = "\n";   // llama.cpp's own rule (common_chat_format_single)
    }
    out = missing + next.substr(past.size());
    return true;
}

/**
 * Completion loop's short-term states:
 * - stop generation position
 * - token chars caching
 * - current assistant message being generated
 */
static llama_pos stop_generation_position;
static std::string cached_token_chars;
static std::ostringstream assistant_ss;

static void reset_short_term_states() {
    stop_generation_position = 0;
    cached_token_chars.clear();
    assistant_ss.str("");
}

/** While it lives, a prompt is being read, so Stop may break off a decode. */
struct reading_scope {
    reading_scope() { g_reading = true; }
    ~reading_scope() { g_reading = false; }
};

/**
 * (2.95.11) After a decode was broken off part way: the cache goes back to the batches read whole,
 * so the next message reads on from there. Emptied when this model's memory can't do that.
 */
static void keep_whole_batches() {
    const bool rolls = llama_model_is_recurrent(g_model) || llama_model_is_hybrid(g_model);
    if (rolls || !g_kv_valid || (size_t) current_position != g_kv_tokens.size()
            || !llama_memory_seq_rm(llama_get_memory(g_context), 0, current_position, -1)) {
        clear_cache();
    }
}

/**
 * Decodes tokens[from..] at the current position, in batches, keeping [g_kv_tokens] in step.
 * Shifts the context when a batch wouldn't fit. 0 = ok, 1 = failed, (2.95.11) [STOPPED] = Stop was
 * tapped: the cache holds what was read so far, and [g_kv_tokens] says what that is.
 */
static int decode_tokens(const llama_tokens &tokens, size_t from, const bool compute_last_logit = false) {
    const reading_scope reading;
    for (size_t i = from; i < tokens.size(); i += BATCH_SIZE) {
        if (g_stop) { return STOPPED; }
        const int cur_batch_size = std::min((int) (tokens.size() - i), BATCH_SIZE);
        if (current_position + cur_batch_size >= g_n_ctx - OVERFLOW_HEADROOM) {
            LOGw("%s: Current batch won't fit into context! Shifting...", __func__);
            if (!shift_context()) return 1;
            if (current_position + cur_batch_size >= g_n_ctx - OVERFLOW_HEADROOM) return 1;
        }
        g_batch.clear();
        for (int j = 0; j < cur_batch_size; j++) {
            const bool want_logit = compute_last_logit && (i + j == tokens.size() - 1);
            g_batch.add(tokens[i + j], current_position + j, 0, want_logit);
        }
        const int decode_result = llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, g_batch.get());
        if (decode_result == 2 && g_stop) {
            keep_whole_batches();
            return STOPPED;
        }
        if (decode_result) {
            LOGe("%s: llama_decode failed w/ %d", __func__, decode_result);
            return 1;
        }
        if (g_kv_valid) { g_kv_tokens.insert(g_kv_tokens.end(), tokens.begin() + i, tokens.begin() + i + cur_batch_size); }
        current_position += cur_batch_size;
    }
    return 0;
}

/**
 * Keeps the first [keep] tokens of the cache and drops the rest; false when this model's memory
 * can't drop a range (then the caller rebuilds from nothing).
 */
static bool trim_cache(size_t keep) {
    if (!g_kv_valid) { return false; }
    if (keep >= g_kv_tokens.size()) { return true; }
    if (keep == 0) { clear_cache(); return true; }
    if (!llama_memory_seq_rm(llama_get_memory(g_context), 0, (llama_pos) keep, -1)) { return false; }
    g_kv_tokens.resize(keep);
    current_position = (llama_pos) keep;
    return true;
}

// --- Saved starts -----------------------------------------------------------------------------
// The cache after a long system prompt is written to the app's private cache folder, named by a
// hash of the model file and the exact tokens, and read back instead of decoding the prompt
// again. A file is used only when the tokens stored in it are the same tokens.

static uint64_t fnv1a(uint64_t h, const void *data, size_t n) {
    const auto *p = (const unsigned char *) data;
    for (size_t i = 0; i < n; i++) { h ^= p[i]; h *= 1099511628211ULL; }
    return h;
}

static uint64_t state_hash(const llama_tokens &tokens, size_t n) {
    struct stat st{};
    if (g_model_path.empty() || stat(g_model_path.c_str(), &st) != 0) { return 0; }
    uint64_t h = 1469598103934665603ULL;
    h = fnv1a(h, g_model_path.data(), g_model_path.size());
    const long long size = (long long) st.st_size, mtime = (long long) st.st_mtime;
    h = fnv1a(h, &size, sizeof size);
    h = fnv1a(h, &mtime, sizeof mtime);
    const int q8 = g_cache_q8_active ? 1 : 0;
    h = fnv1a(h, &q8, sizeof q8);
    h = fnv1a(h, tokens.data(), n * sizeof(llama_token));
    return h;
}

/** "<hash>-<tokens>.state": the hash is of the model file and the first <tokens> tokens. */
static std::string state_path(const llama_tokens &tokens, size_t n) {
    if (g_state_dir.empty() || n == 0 || n > tokens.size()) { return ""; }
    const uint64_t h = state_hash(tokens, n);
    if (h == 0) { return ""; }
    char name[64];
    snprintf(name, sizeof name, "/%016llx-%zu.state", (unsigned long long) h, n);
    return g_state_dir + name;
}

/** The longest saved start whose tokens begin [tokens] (at most [limit] of them); 0 if none. */
static size_t find_state(const llama_tokens &tokens, size_t limit) {
    if (g_state_dir.empty()) { return 0; }
    DIR *dir = opendir(g_state_dir.c_str());
    if (!dir) { return 0; }
    size_t best = 0;
    while (auto *e = readdir(dir)) {
        unsigned long long h = 0;
        size_t n = 0;
        char tail[16] = {0};
        if (sscanf(e->d_name, "%16llx-%zu.%10s", &h, &n, tail) != 3 || std::string(tail) != "state") { continue; }
        if (n <= best || n > limit || n > tokens.size()) { continue; }
        if (state_hash(tokens, n) == h) { best = n; }
    }
    closedir(dir);
    return best;
}

/** Keeps the newest few saved starts, under the size cap; removes leftovers of failed writes. */
static void prune_states() {
    DIR *dir = opendir(g_state_dir.c_str());
    if (!dir) { return; }
    struct entry { std::string path; time_t mtime; long long size; };
    std::vector<entry> files;
    while (auto *e = readdir(dir)) {
        const std::string name = e->d_name;
        const std::string path = g_state_dir + "/" + name;
        if (ends_with(name, ".tmp")) { unlink(path.c_str()); continue; }
        if (!ends_with(name, ".state")) { continue; }
        struct stat st{};
        if (stat(path.c_str(), &st) == 0) { files.push_back({path, st.st_mtime, (long long) st.st_size}); }
    }
    closedir(dir);
    std::sort(files.begin(), files.end(), [](const entry &a, const entry &b) { return a.mtime > b.mtime; });
    long long total = 0;
    for (size_t i = 0; i < files.size(); i++) {
        total += files[i].size;
        if ((int) i >= STATE_MAX_FILES || total > STATE_MAX_BYTES) { unlink(files[i].path.c_str()); }
    }
}

/** Reads the saved start for tokens[0..n) into an empty cache; false (and an empty cache) if it doesn't match. */
static bool load_state(const llama_tokens &tokens, size_t n) {
    const std::string path = state_path(tokens, n);
    if (path.empty()) { return false; }
    clear_cache();
    llama_tokens stored(n + 1);
    size_t count = 0;
    const size_t read = llama_state_seq_load_file(g_context, path.c_str(), 0, stored.data(), stored.size(), &count);
    if (read == 0 || count != n || !std::equal(stored.begin(), stored.begin() + (long) n, tokens.begin())) {
        LOGw("%s: saved start didn't match; reading the prompt instead", __func__);
        clear_cache();
        unlink(path.c_str());
        return false;
    }
    utime(path.c_str(), nullptr);   // newest first when pruning
    g_kv_tokens.assign(tokens.begin(), tokens.begin() + (long) n);
    current_position = (llama_pos) n;
    LOGi("%s: read a saved start of %zu tokens", __func__, n);
    return true;
}

/** Saves the cache, which holds exactly tokens[0..n). */
static void save_state(const llama_tokens &tokens, size_t n) {
    const std::string path = state_path(tokens, n);
    if (path.empty()) { return; }
    if ((long long) llama_state_seq_get_size(g_context, 0) > STATE_MAX_BYTES / 2) {
        LOGi("%s: start too big to save", __func__);
        return;
    }
    const std::string tmp = path + ".tmp";
    if (llama_state_seq_save_file(g_context, tmp.c_str(), 0, tokens.data(), n) > 0) {
        // (2.95.11) On the disk before it gets its name. Only the tokens in it are checked when it's
        // read back, so a file whose pages were lost with the power would be read as a real one.
        const int fd = open(tmp.c_str(), O_RDONLY | O_CLOEXEC);
        const bool kept = fd >= 0 && fsync(fd) == 0;
        if (fd >= 0) { close(fd); }
        if (!kept || rename(tmp.c_str(), path.c_str()) != 0) {
            LOGw("%s: couldn't keep the saved start", __func__);
            unlink(tmp.c_str());
        } else {
            LOGi("%s: saved a start of %zu tokens", __func__, n);
        }
    } else {
        unlink(tmp.c_str());
    }
    prune_states();
}

/** After the prompt: the grammar starts now, or once the model's reasoning is over. */
static void start_grammar() {
    if (g_grammar.empty()) { return; }
    // (2.34) Any model whose thinking is on, Gemma 4's thought channel included.
    if (g_prompt_opened_think || (g_thinking_enabled && (g_template_thinks || g_jinja_thinking))) {
        g_grammar_waiting = true;
    } else {
        attach_grammar();
    }
}

/**
 * While [g_grammar_waiting]: attach the grammar after "</think>" (or, 2.34, Gemma 4's "<channel|>"),
 * or at once if no reasoning starts.
 */
static void maybe_attach_grammar() {
    const std::string s = assistant_ss.str();
    if (s.find("</think>") != std::string::npos) { attach_grammar(); return; }
    if (g_channel_thinking && s.find("<channel|>") != std::string::npos) { attach_grammar(); return; }
    if (g_prompt_opened_think) { return; }
    const size_t start = s.find_first_not_of(" \t\r\n");
    if (start == std::string::npos) { return; }
    const std::string head7 = s.substr(start, 7);
    if (std::string("<think>").compare(0, head7.size(), head7) == 0) { return; }   // still may be "<think>"
    if (g_channel_thinking) {
        const std::string head = s.substr(start, 10);
        // Still may be "<|channel>", or in the channel until "<channel|>".
        if (std::string("<|channel>").compare(0, head.size(), head) == 0) { return; }
    }
    attach_grammar();
}

/**
 * Adds the user's turn and reads the prompt for the reply. 0 = ok, 1 = too long, 2 = decode failed,
 * 5 = refused (2.46), 6 = stopped (2.95.11).
 */
static int process_user_prompt(const std::string &said, int n_predict) {
    reset_short_term_states();
    g_last_stop_eog = false;
    const std::string content = defuse_special(said);

    common_chat_msg msg;
    msg.role = ROLE_USER;
    msg.content = content;
    std::vector<common_chat_msg> next_msgs = chat_msgs;
    next_msgs.push_back(msg);
    const std::string prompt = reply_prompt(next_msgs);
    // (2.46) Never read a prompt whose text made markers of its own.
    if (!markers_only_from_template(next_msgs, prompt)) { return 5; }
    const llama_tokens target = tokenize_from_start(prompt);
    const int max_tokens = g_n_ctx - OVERFLOW_HEADROOM;

    int rc;
    std::string text;
    if (g_kv_valid && !g_kv_tokens.empty() && common_prefix(g_kv_tokens, target) == g_kv_tokens.size()
            && target.size() > g_kv_tokens.size()) {
        // The cache is the start of this prompt: read only the rest (exact).
        rc = decode_tokens(target, g_kv_tokens.size(), true);
    } else if (append_text_for(prompt, text)) {
        // Read just the new turn after what the cache holds (as llama.cpp's own chat does).
        auto tokens = common_tokenize(llama_model_get_vocab(g_model), text, /* add_special */ false, /* parse_special */ true);
        if ((int) tokens.size() > max_tokens) {
            LOGw("%s: User prompt too long! Skipped %d tokens!", __func__, (int) tokens.size() - max_tokens);
            tokens.resize(max_tokens);
        }
        rc = tokens.empty() ? 1 : decode_tokens(tokens, 0, true);
    } else {
        // Rebuild: keep what matches, read the rest.
        if ((int) target.size() > max_tokens) {
            LOGe("%s: prompt too long for context! %d tokens, max: %d", __func__, (int) target.size(), max_tokens);
            return 1;
        }
        size_t keep = g_kv_valid ? common_prefix(g_kv_tokens, target) : 0;
        if (keep >= target.size()) { keep = target.size() - 1; }   // the last token gives the logits
        if (!trim_cache(keep)) { clear_cache(); keep = 0; }
        rc = decode_tokens(target, keep, true);
    }
    if (rc) {
        // What's in the cache no longer is the chat; the app replays it before the next message.
        chat_msgs.clear();
        g_cache_matches_render = false;
        g_cache_ends_at_eog = false;
        if (rc == STOPPED) {
            LOGi("%s: stopped at %d tokens", __func__, current_position);
            return STOPPED;
        }
        LOGe("%s: llama_decode() failed!", __func__);
        clear_cache();
        return 2;
    }

    chat_msgs.push_back(msg);
    g_cache_matches_render = false;
    g_cache_ends_at_eog = false;
    stop_generation_position = current_position + n_predict;
    start_grammar();
    LOGi("%s: prompt ready at %d tokens", __func__, current_position);
    return 0;
}

/** The messages Java sends as two arrays of the same length; what one has more of is left out. */
static std::vector<common_chat_msg> messages_of(JNIEnv *env, jobjectArray jroles, jobjectArray jcontents) {
    std::vector<common_chat_msg> msgs;
    const jsize n = std::min(env->GetArrayLength(jroles), env->GetArrayLength(jcontents));
    for (jsize i = 0; i < n; i++) {
        auto jrole = (jstring) env->GetObjectArrayElement(jroles, i);
        auto jcontent = (jstring) env->GetObjectArrayElement(jcontents, i);
        common_chat_msg msg;
        msg.role = text_of(env, jrole);
        msg.content = text_of(env, jcontent);
        env->DeleteLocalRef(jrole);
        env->DeleteLocalRef(jcontent);
        msgs.push_back(std::move(msg));
    }
    return msgs;
}

/** (2.95.11) [guarded], for a call that reads into the cache: after an error nothing in it is trusted. */
template<class F>
static int guarded_read(const char *what, F work) {
    constexpr int THREW = -1;
    const int rc = guarded(what, THREW, work);
    if (rc != THREW) { return rc; }
    reset_long_term_states();
    return 2;
}

/** (2.46) The safety check: markers left in [jtext] after defusing (it should be 0). */
extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_markersAfterDefusing(JNIEnv *env, jobject /*unused*/, jstring jtext) {
    if (!g_model) { return -1; }
    const std::string text = text_of(env, jtext);
    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    int n = 0;
    for (const auto tok: common_tokenize(vocab, defuse_special(text), /* add_special */ false, /* parse_special */ true)) {
        if (is_marker(vocab, tok)) { n++; }
    }
    return n;
}

/** (2.46) The safety check: would this chat (defused, as a real one is) pass the marker check? */
extern "C"
JNIEXPORT jboolean JNICALL
Java_app_localmind_llama_LlamaNative_promptPassesMarkerCheck(JNIEnv *env, jobject /*unused*/, jobjectArray jroles, jobjectArray jcontents, jstring jprompt) {
    if (!g_model) { return JNI_FALSE; }
    std::vector<common_chat_msg> msgs = messages_of(env, jroles, jcontents);
    for (auto &m: msgs) { m.content = defuse_special(m.content); }
    common_chat_msg user;
    user.role = ROLE_USER;
    user.content = defuse_special(text_of(env, jprompt));
    msgs.push_back(user);
    const bool opened = g_prompt_opened_think;
    const bool ok = markers_only_from_template(msgs, reply_prompt(msgs));
    g_prompt_opened_think = opened;
    return ok ? JNI_TRUE : JNI_FALSE;
}

/**
 * (2.95.11) Stop: a prompt being read is broken off, and stays so until this is called with false.
 * The one call here that may come from any thread.
 */
extern "C"
JNIEXPORT void JNICALL
Java_app_localmind_llama_LlamaNative_setStop(JNIEnv * /*env*/, jobject /*unused*/, jboolean stop) {
    g_stop = stop == JNI_TRUE;
}

extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_processUserPrompt(
        JNIEnv *env,
        jobject /*unused*/,
        jstring juser_prompt,
        jint n_predict
) {
    if (!g_model || !g_context) { return 2; }
    return guarded_read("processUserPrompt", [&] { return process_user_prompt(text_of(env, juser_prompt), n_predict); });
}

/**
 * Loads the vision projector (mmproj) that lets the loaded model see photos. 0 = ready,
 * 1 = couldn't load it (wrong file, or made for another model), 2 = it isn't a vision projector.
 */
extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_loadProjector(JNIEnv *env, jobject /*unused*/, jstring jpath, jboolean use_gpu) {
    if (!g_model) { return 1; }
    if (g_mtmd) { return 0; }
    mtmd_context_params params = mtmd_context_params_default();
    // (2.38) On the GPU, the same one the model is on, never just the first llama.cpp found.
    ggml_backend_dev_t projector_gpu = use_gpu ? gpu_of(g_gpu_backend) : nullptr;
    params.use_gpu = projector_gpu != nullptr;
    params.device = projector_gpu;
    params.print_timings = false;
    params.n_threads = thread_count();
    params.warmup = false;
    const std::string path = text_of(env, jpath);
    g_mtmd = guarded("loadProjector", (mtmd_context *) nullptr, [&] { return mtmd_init_from_file(path.c_str(), g_model, params); });
    if (!g_mtmd) {
        LOGe("%s: couldn't load the vision projector", __func__);
        return 1;
    }
    if (!mtmd_support_vision(g_mtmd)) {
        mtmd_free(g_mtmd);
        g_mtmd = nullptr;
        return 2;
    }
    return 0;
}

/** [process_user_prompt] with a photo of [width] x [height] pixels, three bytes each, before the text. */
static int process_user_photo(const std::string &typed, const std::vector<unsigned char> &rgb, int width, int height, int n_predict) {
    reset_short_term_states();
    g_last_stop_eog = false;

    const std::string said = defuse_special(typed);

    // The prompt with the photo's marker where its pixels go; the chat keeps "[photo]" there.
    common_chat_msg msg;
    msg.role = ROLE_USER;
    msg.content = std::string(mtmd_default_marker()) + "\n" + said;
    std::vector<common_chat_msg> next_msgs = chat_msgs;
    next_msgs.push_back(msg);
    const std::string prompt = reply_prompt(next_msgs);
    // (2.46) As for a message without a photo (the photo's own marker isn't a token).
    if (!markers_only_from_template(next_msgs, prompt)) { return 5; }
    std::string text;
    if (!append_text_for(prompt, text)) {
        clear_cache();
        text = prompt;
    }

    mtmd_bitmap *bitmap = mtmd_bitmap_init((uint32_t) width, (uint32_t) height, rgb.data());
    if (!bitmap) { return 4; }

    mtmd_input_text input;
    input.text = text.c_str();
    input.text_len = text.size();
    input.add_special = templated() && current_position == 0;   // BOS only at the very start
    input.parse_special = true;                                 // message text was defused

    mtmd_input_chunks *chunks = mtmd_input_chunks_init();
    const mtmd_bitmap *bitmaps[] = { bitmap };
    const int32_t tokenized = mtmd_tokenize(g_mtmd, chunks, &input, bitmaps, 1);
    mtmd_bitmap_free(bitmap);
    if (tokenized != 0) {
        LOGe("%s: mtmd_tokenize failed w/ %d", __func__, tokenized);
        mtmd_input_chunks_free(chunks);
        return 4;
    }

    // The photo plus the text must fit, with room left for the reply.
    const llama_pos needed = mtmd_helper_get_n_pos(chunks);
    if (current_position + needed + std::min((int) n_predict, 256) >= g_n_ctx - OVERFLOW_HEADROOM) {
        LOGw("%s: photo and prompt need %d positions; only %d left", __func__, (int) needed, g_n_ctx - current_position);
        mtmd_input_chunks_free(chunks);
        return 1;
    }

    llama_pos new_position = current_position;
    const reading_scope reading;
    if (g_stop) {
        mtmd_input_chunks_free(chunks);
        chat_msgs.clear();
        g_cache_matches_render = false;
        g_cache_ends_at_eog = false;
        return STOPPED;
    }
    const int32_t evaluated = mtmd_helper_eval_chunks(
            g_mtmd, g_context, chunks, current_position, /* seq_id */ 0, BATCH_SIZE, /* logits_last */ true, &new_position);
    mtmd_input_chunks_free(chunks);
    // Pixels aren't tokens: from here the cache can only be added to, or rebuilt.
    g_kv_valid = false;
    g_kv_tokens.clear();
    if (evaluated != 0) {
        LOGe("%s: mtmd_helper_eval_chunks failed w/ %d", __func__, evaluated);
        clear_cache();
        chat_msgs.clear();
        return g_stop ? STOPPED : 2;
    }
    current_position = new_position;
    msg.content = "[photo]\n" + said;
    chat_msgs.push_back(msg);
    g_cache_matches_render = false;
    g_cache_ends_at_eog = false;
    stop_generation_position = current_position + n_predict;
    start_grammar();
    return 0;
}

/**
 * Like processUserPrompt, with one photo ([rgb]: width x height x 3 bytes) placed before the text.
 * 0 = ok, 1 = too long for the context, 2 = decode failed, 3 = no projector, 4 = the photo
 * couldn't be prepared, 5 and 6 as for processUserPrompt.
 */
extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_processUserPromptWithImage(
        JNIEnv *env,
        jobject /*unused*/,
        jstring juser_prompt,
        jbyteArray jrgb,
        jint width,
        jint height,
        jint n_predict
) {
    if (!g_mtmd || !g_model || !g_context) { return 3; }
    // (2.95.11) Counted in 64 bits: in 32, a large enough width and height wrap round to a small
    // number, and could match an array far smaller than the photo they describe.
    const jsize bytes = env->GetArrayLength(jrgb);
    if (width <= 0 || height <= 0 || (int64_t) width * height > INT32_MAX / 3 || (int64_t) width * height * 3 != bytes) { return 4; }
    return guarded_read("processUserPromptWithImage", [&] {
        std::vector<unsigned char> rgb((size_t) bytes);
        env->GetByteArrayRegion(jrgb, 0, bytes, reinterpret_cast<jbyte *>(rgb.data()));
        return process_user_photo(text_of(env, juser_prompt), rgb, width, height, n_predict);
    });
}

/** True once a vision projector is loaded for the current model. */
extern "C"
JNIEXPORT jboolean JNICALL
Java_app_localmind_llama_LlamaNative_hasProjector(JNIEnv * /*env*/, jobject /*unused*/) {
    return g_mtmd != nullptr;
}

/** The next piece of the reply in [out] ("" while a character is incomplete); false when it ends. */
static bool next_piece(std::string &out) {
    out.clear();
    // Infinite text generation via context shifting
    if (current_position >= g_n_ctx - OVERFLOW_HEADROOM) {
        LOGw("%s: Context full! Shifting...", __func__);
        if (!shift_context()) return false;
    }

    // Stop if reaching the marked position
    if (current_position >= stop_generation_position) {
        LOGw("%s: STOP: hitting stop position: %d", __func__, stop_generation_position);
        return false;
    }

    // Sample next token
    const auto new_token_id = common_sampler_sample(g_sampler, g_context, -1);
    common_sampler_accept(g_sampler, new_token_id, true);

    // Populate the batch with new token, then decode
    g_batch.clear();
    g_batch.add(new_token_id, current_position, 0, true);
    if (llama_process(g_context, LLAMA_PROCESS_TYPE_DECODE, g_batch.get()) != 0) {
        LOGe("%s: llama_decode() failed for generated token", __func__);
        return false;
    }

    // Update position
    current_position++;
    if (g_kv_valid) { g_kv_tokens.push_back(new_token_id); }

    // Stop if next token is EOG
    if (llama_vocab_is_eog(llama_model_get_vocab(g_model), new_token_id)) {
        LOGd("id: %d,\tIS EOG!\nSTOP.", new_token_id);
        // Kept as written; when the prompt opened <think>, the reply began inside it.
        common_chat_msg reply;
        reply.role = ROLE_ASSISTANT;
        reply.content = (g_prompt_opened_think ? "<think>\n" : "") + assistant_ss.str();
        chat_msgs.push_back(reply);
        g_cache_ends_at_eog = true;
        g_last_stop_eog = true;
        return false;
    }

    // If not EOG, convert to text
    auto new_token_chars = common_token_to_piece(g_context, new_token_id);
    cached_token_chars += new_token_chars;

    // Only whole characters go out. (2.95.11) A byte that can't belong to one goes out as U+FFFD: it
    // used to hold back every word after it, so the rest of the reply was never shown.
    out = text_codec::take_whole(cached_token_chars);
    LOGv("id: %d,\tout: `%s`,\theld: %zu", new_token_id, out.c_str(), cached_token_chars.size());
    if (!out.empty()) {
        assistant_ss << out;
        if (g_grammar_waiting) { maybe_attach_grammar(); }
    }
    return true;
}

extern "C"
JNIEXPORT jstring JNICALL
Java_app_localmind_llama_LlamaNative_generateNextToken(
        JNIEnv *env,
        jobject /*unused*/
) {
    std::string piece;
    if (!g_model || !g_context || !g_sampler) { return nullptr; }
    if (!guarded("generateNextToken", false, [&] { return next_piece(piece); })) { return nullptr; }
    return java_text(env, piece);
}


extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_contextSize(JNIEnv * /*env*/, jobject /*unused*/) {
    return g_n_ctx;
}

extern "C"
JNIEXPORT jboolean JNICALL
Java_app_localmind_llama_LlamaNative_lastStopWasEog(JNIEnv * /*env*/, jobject /*unused*/) {
    return g_last_stop_eog ? JNI_TRUE : JNI_FALSE;
}

/**
 * Replace the sampler, e.g. when the persona's temperature differs. Takes any grammar off.
 */
extern "C"
JNIEXPORT void JNICALL
Java_app_localmind_llama_LlamaNative_setSampling(
        JNIEnv * /*env*/, jobject /*unused*/, jfloat temp, jfloat top_p, jint top_k) {
    if (!g_model) { return; }
    g_temp = temp;
    g_top_p = top_p;
    g_top_k = top_k;
    g_grammar.clear();
    g_grammar_patterns.clear();
    g_grammar_waiting = false;
    if (g_sampler) { common_sampler_free(g_sampler); }
    g_sampler = build_sampler(false);
}

/**
 * A GBNF grammar for the next reply (after setSampling, before the prompt). With trigger patterns
 * it's lazy: the reply is free until a pattern matches (the grammar starts at its first group).
 * It starts after any reasoning. 0 = will be used, 1 = it doesn't parse (the reply is then free).
 */
extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_setGrammar(
        JNIEnv *env, jobject /*unused*/, jstring jgrammar, jobjectArray jpatterns) {
    if (!g_model) { return 1; }
    const std::string grammar = text_of(env, jgrammar);
    std::vector<std::string> patterns;
    const int n = jpatterns ? env->GetArrayLength(jpatterns) : 0;
    for (int i = 0; i < n; i++) {
        auto jp = (jstring) env->GetObjectArrayElement(jpatterns, i);
        patterns.push_back(text_of(env, jp));
        env->DeleteLocalRef(jp);
    }
    if (grammar.empty() || grammar.size() > 64 * 1024) { return 1; }
    // Checked now: a grammar that doesn't build is never kept.
    g_grammar = grammar;
    g_grammar_patterns = patterns;
    common_sampler *probe = nullptr;
    common_params_sampling sparams;
    sparams.grammar = common_grammar(COMMON_GRAMMAR_TYPE_USER, g_grammar);
    sparams.grammar_lazy = !patterns.empty();
    for (const auto &pattern : patterns) {
        sparams.grammar_triggers.push_back({COMMON_GRAMMAR_TRIGGER_TYPE_PATTERN, pattern, LLAMA_TOKEN_NULL});
    }
    try {
        probe = common_sampler_init(g_model, sparams);
    } catch (...) {
        probe = nullptr;
    }
    if (!probe) {
        LOGw("%s: grammar doesn't parse; not used", __func__);
        g_grammar.clear();
        g_grammar_patterns.clear();
        return 1;
    }
    common_sampler_free(probe);
    return 0;
}

/**
 * Writes [text] into the reply being generated, as if the model had written it, and lets the model
 * go on from there (1.65): a tool's result after the model's call. It's read as plain text (special
 * tokens in it stay words), kept in the reply's history, and doesn't count against its length. A
 * grammar starts afresh, so a second call is held to its form too. 0 = ok, 1 = no room, 2 = failed.
 */
static int append_to_reply(const std::string &text) {
    if (!g_model || !g_context || text.empty()) { return 2; }
    const llama_tokens tokens = common_tokenize(llama_model_get_vocab(g_model), text, /* add_special */ false, /* parse_special */ false);
    if (current_position + (int) tokens.size() + 64 >= g_n_ctx - OVERFLOW_HEADROOM) { return 1; }
    if (decode_tokens(tokens, 0, /* compute_last_logit */ true) != 0) { return 2; }
    // A character the model had only begun is dropped (half of one isn't text); the result follows.
    // (2.92) Defused as it's kept: the reply becomes an assistant turn in the next prompt, which
    // markers_only_from_template doesn't check, and a full rebuild tokenizes it with special
    // tokens parsed. Kept raw, a marker inside a tool's result could open a real turn there.
    assistant_ss << defuse_special(text);
    cached_token_chars.clear();
    stop_generation_position += (llama_pos) tokens.size();
    g_cache_ends_at_eog = false;
    if (!g_grammar.empty() && !g_grammar_waiting) { attach_grammar(); }
    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_appendToReply(JNIEnv *env, jobject /*unused*/, jstring jtext) {
    const std::string text = text_of(env, jtext);
    if (text.size() > 16 * 1024) { return 1; }
    return guarded("appendToReply", 2, [&] { return append_to_reply(text); });
}

/** True when the last prompt ended inside an open <think> block (the reply starts mid-reasoning). */
extern "C"
JNIEXPORT jboolean JNICALL
Java_app_localmind_llama_LlamaNative_promptOpensThink(JNIEnv * /*env*/, jobject /*unused*/) {
    return g_prompt_opened_think ? JNI_TRUE : JNI_FALSE;
}

/**
 * Engine options, set before prepare(): the model's own chat template, an 8-bit cache, and a
 * folder for saved starts ("" = off). The template choice also applies at once to a loaded model.
 */
extern "C"
JNIEXPORT void JNICALL
Java_app_localmind_llama_LlamaNative_setEngineOptions(
        JNIEnv *env, jobject /*unused*/, jboolean jinja, jboolean cache8bit, jstring jstate_dir) {
    g_jinja_allowed = jinja == JNI_TRUE;
    g_cache_q8 = cache8bit == JNI_TRUE;
    g_state_dir = text_of(env, jstate_dir);
    while (!g_state_dir.empty() && g_state_dir.back() == '/') { g_state_dir.pop_back(); }
    if (g_model && g_chat_templates) {
        check_jinja();
        // The cache no longer matches how the chat would be written.
        reset_long_term_states(g_context != nullptr);
    }
}

/** True when the loaded model's cache is 8-bit. */
extern "C"
JNIEXPORT jboolean JNICALL
Java_app_localmind_llama_LlamaNative_cacheIs8Bit(JNIEnv * /*env*/, jobject /*unused*/) {
    return g_cache_q8_active ? JNI_TRUE : JNI_FALSE;
}

/** True when the loaded model's own chat template is in use. */
extern "C"
JNIEXPORT jboolean JNICALL
Java_app_localmind_llama_LlamaNative_usesModelTemplate(JNIEnv * /*env*/, jobject /*unused*/) {
    return g_use_jinja ? JNI_TRUE : JNI_FALSE;
}

extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_usedTokens(JNIEnv * /*env*/, jobject /*unused*/) {
    return current_position;
}

extern "C"
JNIEXPORT jboolean JNICALL
Java_app_localmind_llama_LlamaNative_supportsThinking(JNIEnv * /*env*/, jobject /*unused*/) {
    return (g_template_thinks || g_jinja_thinking) ? JNI_TRUE : JNI_FALSE;
}

extern "C"
JNIEXPORT void JNICALL
Java_app_localmind_llama_LlamaNative_setThinking(JNIEnv * /*env*/, jobject /*unused*/, jboolean enabled) {
    g_thinking_enabled = enabled == JNI_TRUE;
}

/**
 * Sets the chat to a whole conversation (system prompt + earlier turns). roles[i] is "system",
 * "user" or "assistant". What the cache already holds of it is kept (the same persona, a
 * regenerate, an edit near the end); a long system prompt is read from its saved start when
 * there is one, and saved after it is read. The next processUserPrompt continues from here.
 * Returns 0 on success, 1 if it doesn't fit the context, 2 if decoding failed, (2.95.11) 6 if stopped.
 */
static int load_conversation(std::vector<common_chat_msg> msgs) {
    reset_short_term_states();
    g_last_stop_eog = false;
    if (g_sampler) { common_sampler_reset(g_sampler); }
    for (auto &msg: msgs) { msg.content = defuse_special(msg.content); }
    const int n = (int) msgs.size();

    // The history as the next prompt will write it, ending at the last message's end-of-turn.
    std::string formatted;
    const bool as_next = history_part(msgs, formatted);
    if (!as_next) { formatted = render_chat(msgs, /* add_generation_prompt */ false); }
    const llama_tokens tokens = msgs.empty() ? llama_tokens() : tokenize_from_start(formatted);
    if ((int) tokens.size() > g_n_ctx - OVERFLOW_HEADROOM) {
        LOGe("%s: conversation too long for context! %d tokens, max: %d",
             __func__, (int) tokens.size(), g_n_ctx - OVERFLOW_HEADROOM);
        reset_long_term_states();
        return 1;
    }

    // The system prompt's tokens: where context shifting keeps from, and what a saved start holds.
    size_t system_tokens = 0;
    if (!msgs.empty() && msgs[0].role == ROLE_SYSTEM) {
        const std::vector<common_chat_msg> only_system(msgs.begin(), msgs.begin() + 1);
        system_tokens = common_prefix(tokenize_from_start(render_chat(only_system, false)), tokens);
    }

    size_t keep = g_kv_valid ? common_prefix(g_kv_tokens, tokens) : 0;
    size_t reused = keep;
    bool loaded = false;
    // A saved start that goes further than what the cache already holds.
    if (!g_state_dir.empty() && system_tokens > keep) {
        const size_t saved = find_state(tokens, system_tokens);
        if (saved > keep && (int) saved >= STATE_MIN_TOKENS) {
            loaded = load_state(tokens, saved);
            if (loaded) { keep = reused = saved; }
        }
    }
    if (!loaded) {
        if (!trim_cache(keep)) { clear_cache(); keep = reused = 0; }
        current_position = (llama_pos) keep;
    }

    // What stays the same from chat to chat is saved as soon as it's been read, when the app has said
    // what that is (2.96.1: the persona's words and the tools', never the date or a memory). Otherwise
    // what the system prompt shares with the last one, once it's seen twice, so one-off prompts never
    // write.
    const llama_tokens system_now(tokens.begin(), tokens.begin() + (long) system_tokens);
    size_t stable = common_prefix(g_last_system, system_now);
    g_last_system = system_now;
    const std::string start = defuse_special(g_start);
    if (!start.empty() && system_tokens > 0 && msgs[0].content.compare(0, start.size(), start) == 0) {
        common_chat_msg only_start = msgs[0];
        only_start.content = start;
        stable = std::min(system_tokens, common_prefix(tokenize_from_start(render_chat({ only_start }, false)), tokens));
    }

    int rc = 0;
    if (!g_state_dir.empty() && (int) stable >= STATE_MIN_TOKENS && find_state(tokens, stable) < stable) {
        // The cache must hold exactly that part when it's saved: back to it (a hybrid model can't
        // drop a range, so it saves another time), or read up to it.
        if (keep > stable && trim_cache(stable)) { keep = stable; }
        if (keep <= stable) {
            rc = decode_tokens(llama_tokens(tokens.begin(), tokens.begin() + (long) stable), keep);
            if (rc == 0 && current_position == (llama_pos) stable && g_kv_valid) { save_state(tokens, stable); }
            keep = stable;
        }
    }
    if (rc == 0) { rc = decode_tokens(tokens, std::max(keep, (size_t) current_position)); }
    if (rc == STOPPED) {
        // The part that was read stays, and the next replay starts from it.
        chat_msgs.clear();
        g_cache_matches_render = false;
        g_cache_ends_at_eog = false;
        LOGi("%s: stopped at %d of %d tokens", __func__, current_position, (int) tokens.size());
        return STOPPED;
    }
    if (rc) {
        LOGe("%s: llama_decode() failed!", __func__);
        reset_long_term_states();
        return 2;
    }

    chat_msgs = msgs;
    system_prompt_position = (llama_pos) std::min(system_tokens, tokens.size());
    g_cache_matches_render = !as_next;
    g_cache_ends_at_eog = as_next;
    LOGi("%s: %d messages, %d tokens (system: %d, reused: %d)", __func__, n, current_position,
         system_prompt_position, (int) reused);
    return 0;
}

/**
 * (2.96.1) The beginning of the next chats' system prompt that never changes, "" when that isn't
 * known: [load_conversation] keeps it as a saved start the first time it's read.
 */
extern "C"
JNIEXPORT void JNICALL
Java_app_localmind_llama_LlamaNative_setStart(JNIEnv *env, jobject /*unused*/, jstring jstart) {
    g_start = text_of(env, jstart);
}

extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_loadConversation(
        JNIEnv *env, jobject /*unused*/, jobjectArray jroles, jobjectArray jcontents) {
    if (!g_model || !g_context || env->GetArrayLength(jroles) != env->GetArrayLength(jcontents)) { return 2; }
    return guarded_read("loadConversation", [&] { return load_conversation(messages_of(env, jroles, jcontents)); });
}

extern "C"
JNIEXPORT void JNICALL
Java_app_localmind_llama_LlamaNative_unload(JNIEnv * /*unused*/, jobject /*unused*/) {
    // Reset long-term & short-term states
    reset_long_term_states(/* clear_kv_cache */ g_context != nullptr);
    reset_short_term_states();

    // Free up resources (null-safe, so a failed prepare() can be cleaned up too)
    if (g_mtmd) { mtmd_free(g_mtmd); }
    g_mtmd = nullptr;
    if (g_sampler) { common_sampler_free(g_sampler); }
    g_sampler = nullptr;
    g_chat_templates.reset();
    g_use_jinja = false;
    g_jinja_thinking = false;
    g_cache_q8_active = false;
    g_model_path.clear();
    g_grammar.clear();
    g_grammar_patterns.clear();
    g_grammar_waiting = false;
    g_prompt_opened_think = false;
    g_last_system.clear();
    g_batch = common_batch();
    if (g_context) { llama_free(g_context); }
    g_context = nullptr;
    if (g_model) { llama_model_free(g_model); }
    g_model = nullptr;
}

extern "C"
JNIEXPORT void JNICALL
Java_app_localmind_llama_LlamaNative_shutdown(JNIEnv *, jobject /*unused*/) {
    llama_backend_free();
}

// --- Search by meaning --------------------------------------------------------------------------
// A small embedding model (e.g. EmbeddingGemma) held apart from the chat model, with its own
// context, always on the CPU so it never competes for the GPU. A text goes in, a normalised vector
// comes out. Calls are serialised by their own lock, so they may come from another thread than
// the chat's.

constexpr int EMBED_CONTEXT = 2048;
constexpr int EMBED_THREADS = 4;

static std::mutex                g_embed_lock;
static llama_model             * g_embed_model = nullptr;
static llama_context           * g_embed_ctx = nullptr;
static int                       g_embed_n_ctx = 0;
static int                       g_embed_dims = 0;

static void embed_free_locked() {
    if (g_embed_ctx) { llama_free(g_embed_ctx); }
    g_embed_ctx = nullptr;
    if (g_embed_model) { llama_model_free(g_embed_model); }
    g_embed_model = nullptr;
    g_embed_dims = 0;
    g_embed_n_ctx = 0;
}

/** 0 = ready, 1 = the file couldn't be loaded, 2 = it isn't an embedding model, 3 = no memory for its context. */
extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_embedLoad(JNIEnv *env, jobject /*unused*/, jstring jpath) {
    std::lock_guard<std::mutex> lock(g_embed_lock);
    embed_free_locked();

    llama_model_params model_params = llama_model_default_params();
    static ggml_backend_dev_t no_devices[] = { nullptr };
    model_params.devices = no_devices;
    model_params.n_gpu_layers = 0;

    llama_model *model = llama_model_load_from_file(text_of(env, jpath).c_str(), model_params);
    if (!model) { return 1; }
    if (llama_model_has_encoder(model) && llama_model_has_decoder(model)) {
        llama_model_free(model);
        return 2;
    }

    int n_ctx = EMBED_CONTEXT;
    const int trained = llama_model_n_ctx_train(model);
    if (trained > 0 && trained < n_ctx) { n_ctx = trained; }

    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx = n_ctx;
    ctx_params.n_batch = n_ctx;
    ctx_params.n_ubatch = n_ctx;   // non-causal models need the whole text in one micro-batch
    ctx_params.n_seq_max = 1;
    ctx_params.n_threads = EMBED_THREADS;
    ctx_params.n_threads_batch = EMBED_THREADS;
    ctx_params.embeddings = true;
    llama_context *ctx = llama_init_from_model(model, ctx_params);
    if (!ctx) {
        llama_model_free(model);
        return 3;
    }
    if (llama_pooling_type(ctx) == LLAMA_POOLING_TYPE_NONE || llama_pooling_type(ctx) == LLAMA_POOLING_TYPE_RANK) {
        llama_free(ctx);
        llama_model_free(model);
        return 2;
    }
    g_embed_model = model;
    g_embed_ctx = ctx;
    g_embed_n_ctx = n_ctx;
    g_embed_dims = llama_model_n_embd_out(model);
    LOGi("%s: embedding model ready, %d dimensions, context %d", __func__, g_embed_dims, n_ctx);
    return 0;
}

extern "C"
JNIEXPORT jint JNICALL
Java_app_localmind_llama_LlamaNative_embedDimensions(JNIEnv * /*env*/, jobject /*unused*/) {
    std::lock_guard<std::mutex> lock(g_embed_lock);
    return g_embed_dims;
}

/** The text's vector (unit length), or null if no embedding model is loaded or it failed. */
extern "C"
JNIEXPORT jfloatArray JNICALL
Java_app_localmind_llama_LlamaNative_embed(JNIEnv *env, jobject /*unused*/, jstring jtext) {
    std::lock_guard<std::mutex> lock(g_embed_lock);
    if (!g_embed_ctx || g_embed_dims <= 0) { return nullptr; }

    const std::string text = text_of(env, jtext);

    // Special tokens in the text are read as plain text, so a document can't smuggle any in.
    llama_tokens tokens = common_tokenize(g_embed_ctx, text, /* add_special */ true, /* parse_special */ false);
    if (tokens.empty()) { return nullptr; }
    if ((int) tokens.size() > g_embed_n_ctx) { tokens.resize(g_embed_n_ctx); }

    common_batch batch(g_embed_ctx);
    batch.clear();
    for (size_t i = 0; i < tokens.size(); i++) {
        batch.add(tokens[i], (llama_pos) i, 0, true);
    }
    llama_memory_clear(llama_get_memory(g_embed_ctx), true);
    if (llama_process(g_embed_ctx, LLAMA_PROCESS_TYPE_DECODE, batch.get()) < 0) {
        LOGe("%s: decode failed", __func__);
        return nullptr;
    }
    const float *raw = llama_get_embeddings_seq(g_embed_ctx, 0);
    if (!raw) { return nullptr; }

    std::vector<float> out(g_embed_dims);
    common_embd_normalize(raw, out.data(), g_embed_dims, 2);
    jfloatArray result = env->NewFloatArray(g_embed_dims);
    if (result) { env->SetFloatArrayRegion(result, 0, g_embed_dims, out.data()); }
    return result;
}

extern "C"
JNIEXPORT void JNICALL
Java_app_localmind_llama_LlamaNative_embedUnload(JNIEnv * /*env*/, jobject /*unused*/) {
    std::lock_guard<std::mutex> lock(g_embed_lock);
    embed_free_locked();
}

