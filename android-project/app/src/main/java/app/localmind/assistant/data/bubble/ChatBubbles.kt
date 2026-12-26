package app.localmind.assistant.data.bubble

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.content.LocusIdCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.localmind.assistant.BubbleActivity
import app.localmind.assistant.MainActivity
import app.localmind.assistant.R
import app.localmind.assistant.domain.bubble.BubbleChoice
import app.localmind.assistant.domain.bubble.BubbleOutcome
import app.localmind.assistant.domain.bubble.BubbleRules
import app.localmind.assistant.domain.bubble.BubbleTarget
import app.localmind.assistant.domain.persona.Persona
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The badge's colours, from the theme, so the bubble matches the app. */
data class BadgeColors(val text: Int, val background: Int)

/**
 * (1.76) A chat floated over other apps as an Android bubble. A bubble comes from a conversation
 * notification tied to a long-lived shortcut, labelled with the tutor's name only. Nothing from
 * the chat itself (its title, its messages) is put in the notification or the shortcut, so
 * neither the lock screen nor Android's settings ever show what was said.
 *
 * (1.78) A bubble is a tutor's, not one chat's: it opens the chat you last had with that tutor
 * in the bubble, or a new one, so any tutor can float before a message is sent. Which chat that
 * is stays in the app's private settings ("chat_bubbles").
 */
@Singleton
class ChatBubbles @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager: NotificationManager get() = context.getSystemService(NotificationManager::class.java)
    private val chats by lazy { context.getSharedPreferences(CHATS_FILE, Context.MODE_PRIVATE) }

    /** The chat [personaId]'s bubble opens, if one was floated or started there. */
    fun chatFor(personaId: String): String? = chats.getString(personaId, null)?.let(BubbleRules::validId)

    /** [conversationId] is the chat [personaId]'s bubble opens from now on; null: a new chat. */
    fun remember(personaId: String, conversationId: String?) {
        chats.edit().apply { if (conversationId == null) remove(personaId) else putString(personaId, conversationId) }.apply()
    }

    /** Floats [persona]'s bubble. Which chat it opens is [remember]ed by the caller. */
    fun float(persona: Persona, colors: BadgeColors): BubbleOutcome {
        val icon = badgeIcon(persona.badge, colors)
        val tutor = Person.Builder().setName(persona.name).setKey(persona.id).setIcon(icon).setImportant(true).build()
        return post(BubbleRules.tutorShortcutIdFor(persona.id), tutor, icon, tutorUri(persona.id), openTutorIntent(context, persona.id))
    }

    /**
     * (1.82) Floats SlothLlama's own bubble: the sloth on its face, opening on a quick note, with
     * the general assistant in its Chat tab.
     */
    fun floatToolkit(colors: BadgeColors): BubbleOutcome {
        val icon = mascotIcon(colors)
        val sloth = Person.Builder().setName(TOOLKIT_NAME).setKey(BubbleRules.TOOLKIT_ID).setIcon(icon).setImportant(true).build()
        return post(BubbleRules.TOOLKIT_ID, sloth, icon, toolkitUri(), openNotesIntent(context))
    }

    /** (2.36) Whether SlothLlama's own bubble is floating now (not just waiting in the shade). */
    fun toolkitFloating(): Boolean = runCatching {
        manager.activeNotifications.any { it.tag == BubbleRules.TOOLKIT_ID && it.notification.flags and Notification.FLAG_BUBBLE != 0 }
    }.getOrDefault(false)

    /** (2.36) Puts SlothLlama's own bubble away (its notification goes with it). */
    fun putToolkitAway() {
        runCatching { manager.cancel(BubbleRules.TOOLKIT_ID, NOTIFICATION_ID) }
    }

    /** Posts the conversation notification that carries a bubble, and says what became of it. */
    private fun post(shortcutId: String, who: Person, icon: IconCompat, address: Uri, openInApp: Intent): BubbleOutcome {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ||
            !NotificationManagerCompat.from(context).areNotificationsEnabled()
        ) return BubbleOutcome.NOTIFICATIONS_OFF
        val choice = when {
            !manager.areBubblesEnabled() -> BubbleChoice.NONE
            else -> when (manager.bubblePreference) {
                NotificationManager.BUBBLE_PREFERENCE_ALL -> BubbleChoice.ALL
                NotificationManager.BUBBLE_PREFERENCE_SELECTED -> BubbleChoice.SELECTED
                else -> BubbleChoice.NONE
            }
        }
        // A chat you already let bubble (from its notification) floats straight away.
        val chosenBefore = manager.getNotificationChannel(CHANNEL_ID, shortcutId)?.canBubble() == true
        val outcome = BubbleRules.outcomeFor(choice, chosenBefore)
        if (outcome == BubbleOutcome.BUBBLES_OFF) return outcome

        ensureChannel()
        ShortcutManagerCompat.pushDynamicShortcut(
            context,
            ShortcutInfoCompat.Builder(context, shortcutId)
                .setShortLabel(who.name ?: TOOLKIT_NAME)
                .setLongLived(true)
                .setPerson(who)
                .setIcon(icon)
                .setCategories(setOf(CATEGORY))
                .setLocusId(LocusIdCompat(shortcutId))
                .setRank(SHORTCUT_RANK)
                .setIntent(openInApp)
                .build()
        )

        val code = shortcutId.hashCode()
        // Bubbles need a mutable intent (Android adds to it). It names its activity and carries
        // the chat in its data, which a fill-in can't change; the activity checks the id too.
        val bubbleIntent = PendingIntent.getActivity(
            context, code,
            Intent(context, BubbleActivity::class.java).setAction(Intent.ACTION_VIEW).setData(address),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val floating = outcome == BubbleOutcome.FLOATING
        val bubble = NotificationCompat.BubbleMetadata.Builder(bubbleIntent, icon)
            .setDesiredHeight(BUBBLE_HEIGHT_DP)
            // You asked for it, so it opens at once and skips the notification.
            .setAutoExpandBubble(floating)
            .setSuppressNotification(floating)
            .build()
        val you = Person.Builder().setName("You").build()
        val hidden = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_chat)
            .setContentTitle("SlothLlama")
            .setContentText("A chat")
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_chat)
            .setStyle(
                NotificationCompat.MessagingStyle(you)
                    .addMessage(NotificationCompat.MessagingStyle.Message(READY_LINE, System.currentTimeMillis(), who))
            )
            .setShortcutId(shortcutId)
            .setLocusId(LocusIdCompat(shortcutId))
            .addPerson(who)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(
                PendingIntent.getActivity(context, code, openInApp, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            .setBubbleMetadata(bubble)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            // Quiet by its channel (no sound, no buzz), but not "silent": a silent notification
            // leaves the conversations section, and with it the bubble button.
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(shortcutId, NOTIFICATION_ID, notification)
            outcome
        }.getOrDefault(BubbleOutcome.NOTIFICATIONS_OFF)
    }

    /**
     * A chat was deleted or archived: a 1.76 bubble of it goes, with its shortcut, and a tutor's
     * bubble that opened it opens a new chat instead.
     */
    fun remove(conversationIds: Collection<String>) {
        if (conversationIds.isEmpty()) return
        val stale = chats.all.filter { (_, value) -> conversationIds.any { it == value } }.keys
        if (stale.isNotEmpty()) chats.edit().apply { stale.forEach { remove(it) } }.apply()
        val ids = conversationIds.map(BubbleRules::shortcutIdFor)
        runCatching {
            ids.forEach { manager.cancel(it, NOTIFICATION_ID) }
            ShortcutManagerCompat.removeLongLivedShortcuts(context, ids)
        }
    }

    /** Every chat was deleted: 1.76 chat bubbles go; tutors' bubbles stay and open new chats. */
    fun removeAll() {
        chats.edit().clear().apply()
        runCatching {
            manager.activeNotifications.filter { it.tag?.startsWith(BubbleRules.SHORTCUT_PREFIX) == true }
                .forEach { manager.cancel(it.tag, it.id) }
            val ids = ShortcutManagerCompat.getShortcuts(
                context, ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or ShortcutManagerCompat.FLAG_MATCH_CACHED
            ).map { it.id }.filter { it.startsWith(BubbleRules.SHORTCUT_PREFIX) }
            if (ids.isNotEmpty()) ShortcutManagerCompat.removeLongLivedShortcuts(context, ids)
        }
    }

    private fun ensureChannel() {
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Chat bubbles", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Chats you float over other apps. Only the tutor's name shows; never what was said."
                setAllowBubbles(true)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
        )
    }

    /** The tutor's badge (普, 粵, Au, ✦…) on its colour, as the bubble's face. */
    private fun badgeIcon(badge: String, colors: BadgeColors): IconCompat {
        val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(colors.background)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.text
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT
            // Inside the adaptive icon's safe circle, whatever the mask.
            textSize = ICON_PX * if (badge.codePointCount(0, badge.length) > 1) 0.22f else 0.30f
        }
        canvas.drawText(badge, ICON_PX / 2f, ICON_PX / 2f - (paint.descent() + paint.ascent()) / 2f, paint)
        return IconCompat.createWithAdaptiveBitmap(bitmap)
    }

    /** The sloth on the app's moss, inside the adaptive icon's safe circle. */
    private fun mascotIcon(colors: BadgeColors): IconCompat {
        val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(colors.background)
        ContextCompat.getDrawable(context, R.drawable.sloth_llama)?.let { d ->
            val w = (ICON_PX * 0.5f).toInt()
            val h = if (d.intrinsicWidth > 0) w * d.intrinsicHeight / d.intrinsicWidth else w
            val left = (ICON_PX - w) / 2
            val top = (ICON_PX - h) / 2
            d.setBounds(left, top, left + w, top + h)
            d.draw(canvas)
        }
        return IconCompat.createWithAdaptiveBitmap(bitmap)
    }

    companion object {
        const val CHANNEL_ID = "chat_bubbles"
        private const val TOOLKIT_NAME = "SlothLlama"
        private const val CATEGORY = "app.localmind.assistant.category.CHAT"
        private const val NOTIFICATION_ID = 76
        /** After the app's own shortcuts (Mandarin, Cantonese, Flashcards) on a long press. */
        private const val SHORTCUT_RANK = 10
        private const val BUBBLE_HEIGHT_DP = 640
        private const val ICON_PX = 216
        private const val READY_LINE = "Ready in a bubble."
        private const val SCHEME = "slothllama"
        private const val HOST = "bubble"
        private const val CHATS_FILE = "chat_bubbles"

        private fun tutorUri(personaId: String): Uri =
            Uri.Builder().scheme(SCHEME).authority(HOST).appendPath("tutor").appendPath(personaId).build()

        private fun toolkitUri(): Uri =
            Uri.Builder().scheme(SCHEME).authority(HOST).apply { BubbleRules.TOOLKIT_SEGMENTS.forEach { appendPath(it) } }.build()

        /** What a bubble was opened for, read from the intent's data (never its extras). */
        fun targetOf(intent: Intent?): BubbleTarget? =
            intent?.data?.takeIf { it.scheme == SCHEME && it.host == HOST }?.pathSegments?.let(BubbleRules::targetOf)

        /** Opens a chat full size in SlothLlama: from a bubble or a 1.76 bubble's notification or shortcut. */
        fun openChatIntent(context: Context, conversationId: String): Intent = mainIntent(context, BubbleRules.shortcutIdFor(conversationId))

        /** Opens a tutor's bubble chat full size (or a new chat with it): from its notification or shortcut. */
        fun openTutorIntent(context: Context, personaId: String): Intent = mainIntent(context, BubbleRules.tutorShortcutIdFor(personaId))

        /**
         * (1.85.2) Opens the app from inside a bubble (or another small window of ours) without
         * crashing. A start whose source is the bubble's own task was cancelled by Android 16
         * (START_CANCELED, thrown as "Activity could not be started"), so the app is started from
         * the application instead, with no bubble task to inherit; failing that, through a
         * PendingIntent the bubble, being on screen, is allowed to send. Never throws.
         */
        fun openApp(context: Context, intent: Intent): Boolean {
            try {
                context.applicationContext.startActivity(intent)
                return true
            } catch (e: RuntimeException) {
                Log.w(TAG, "Couldn't open the app directly; trying a pending intent", e)
            }
            return try {
                val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                        .toBundle()
                } else null
                PendingIntent.getActivity(context, OPEN_APP_REQUEST, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    .send(context, 0, null, null, null, null, options)
                true
            } catch (e: Exception) {
                Log.e(TAG, "Couldn't open the app from the bubble", e)
                false
            }
        }

        private const val TAG = "ChatBubbles"
        private const val OPEN_APP_REQUEST = 0x5107

        /** (1.82) Opens the Notes page, at [noteId] when given. */
        fun openNotesIntent(context: Context, noteId: String? = null): Intent =
            mainIntent(context, noteId?.let { BubbleRules.NOTE_PREFIX + it } ?: BubbleRules.NOTES_TARGET)

        private fun mainIntent(context: Context, target: String): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_SHORTCUT)
                .putExtra(MainActivity.EXTRA_TARGET, target)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
