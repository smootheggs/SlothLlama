// (2.44.1) Imported: in a build script, "java" on its own is the Java extension, not the package.
import java.util.Properties

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

// llama.cpp for Android (GGUF models). Native code is built from the pinned
// git submodule at ../third_party/llama.cpp — run `git submodule update --init` first.

// GPU: llama.cpp's OpenCL backend (tuned for Qualcomm Adreno) is built when
// scripts/fetch-opencl.sh has prepared the pinned OpenCL headers and loader (CI always runs it).
// Without them the app builds CPU-only. At runtime the backend is optional: if the tablet's
// OpenCL driver can't be opened, llama.cpp quietly stays on the CPU.
val openClDir = rootProject.file("third_party/opencl")
val openClLibrary = openClDir.resolve("lib/arm64-v8a/libOpenCL.so")
val withOpenCl = openClLibrary.isFile && openClDir.resolve("include/CL/cl.h").isFile
// (2.38) The Vulkan experiment: llama.cpp's Vulkan backend (for Mali GPUs) is built only when
// scripts/fetch-vulkan.sh has prepared the pinned headers (CI runs it when the workflow is started
// by hand with "Vulkan experiment" ticked). It's built as libsloth-vk.so, which the app opens only
// when you try Vulkan in the benchmark; chats use it only for a model it measured faster.
val vulkanDir = rootProject.file("third_party/vulkan")
val vulkanPaths = vulkanDir.resolve("paths.properties").takeIf { it.isFile }?.let { f ->
    Properties().apply { f.inputStream().use { load(it) } }
}
val vulkanGlslc = vulkanPaths?.getProperty("glslc")?.let { file(it) }?.takeIf { it.canExecute() }
val vulkanLibrary = vulkanPaths?.getProperty("libvulkan")?.let { file(it) }?.takeIf { it.isFile }
val withVulkan = vulkanGlslc != null && vulkanLibrary != null && vulkanDir.resolve("include/vulkan/vulkan.hpp").isFile
if (withVulkan) logger.lifecycle("llama.cpp: also building the Vulkan backend (experiment)")
// CI sets SLOTH_CCACHE to ccache's path, so unchanged C++ isn't compiled again on every build.
val ccache = providers.environmentVariable("SLOTH_CCACHE").orNull?.takeIf { file(it).canExecute() }
logger.lifecycle(if (withOpenCl) "llama.cpp: building with the GPU (OpenCL) backend" else "llama.cpp: CPU only (run scripts/fetch-opencl.sh for the GPU backend)")

android {
    namespace = "app.localmind.llama"
    compileSdk = 35
    ndkVersion = "29.0.13113456"

    defaultConfig {
        minSdk = 33
        consumerProguardFiles("consumer-rules.pro")

        ndk {
            // The Y700 is arm64; x86_64 only matters for emulators.
            abiFilters += listOf("arm64-v8a")
        }
        externalNativeBuild {
            cmake {
                // Release native code even in debug app builds — debug llama.cpp is ~10x slower.
                arguments += "-DCMAKE_BUILD_TYPE=Release"
                arguments += "-DBUILD_SHARED_LIBS=ON"
                arguments += "-DLLAMA_BUILD_APP=OFF"
                arguments += "-DLLAMA_BUILD_COMMON=ON"
                arguments += "-DLLAMA_BUILD_TESTS=OFF"
                arguments += "-DLLAMA_BUILD_EXAMPLES=OFF"
                arguments += "-DLLAMA_BUILD_SERVER=OFF"
                arguments += "-DLLAMA_BUILD_TOOLS=OFF"
                // Photos: libmtmd (vision projectors / mmproj) on its own, without the other tools.
                arguments += "-DLLAMA_BUILD_MTMD=ON"
                arguments += "-DMTMD_VIDEO=OFF"
                arguments += "-DLLAMA_OPENSSL=OFF"
                arguments += "-DLLAMA_CURL=OFF"
                arguments += "-DGGML_NATIVE=OFF"
                arguments += "-DGGML_BACKEND_DL=ON"
                arguments += "-DGGML_CPU_ALL_VARIANTS=ON"
                arguments += "-DGGML_LLAMAFILE=OFF"
                if (ccache != null) {
                    arguments += "-DCMAKE_C_COMPILER_LAUNCHER=$ccache"
                    arguments += "-DCMAKE_CXX_COMPILER_LAUNCHER=$ccache"
                }
                if (withOpenCl) {
                    arguments += "-DGGML_OPENCL=ON"
                    arguments += "-DGGML_OPENCL_EMBED_KERNELS=ON"
                    arguments += "-DGGML_OPENCL_USE_ADRENO_KERNELS=ON"
                    arguments += "-DOpenCL_INCLUDE_DIR=${openClDir.resolve("include").absolutePath}"
                    arguments += "-DOpenCL_LIBRARY=${openClLibrary.absolutePath}"
                }
                if (withVulkan) {
                    arguments += "-DGGML_VULKAN=ON"
                    arguments += "-DVulkan_INCLUDE_DIR=${vulkanDir.resolve("include").absolutePath}"
                    arguments += "-DVulkan_LIBRARY=${vulkanLibrary!!.absolutePath}"
                    arguments += "-DVulkan_GLSLC_EXECUTABLE=${vulkanGlslc!!.absolutePath}"
                    arguments += "-DSPIRV-Headers_DIR=${vulkanDir.resolve("spirv/cmake").absolutePath}"
                }
            }
        }
    }

    externalNativeBuild {
        cmake {
            path("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
}
