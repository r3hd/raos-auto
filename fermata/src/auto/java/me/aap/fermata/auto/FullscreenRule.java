package me.aap.fermata.auto;

import androidx.annotation.Nullable;

import java.util.Locale;

/** Which of a player's buttons opens the full screen, and which one leaves it. */
final class FullscreenRule {
	enum Button {ENTER, EXIT, NONE}

	private static final String[] FULL =
			{"full screen", "fullscreen", "full-screen", "ملء الشاشة", "الشاشة الكاملة", "شاشة كاملة",
					"كامل الشاشة"};
	private static final String[] LEAVE =
			{"exit", "leave", "close", "minimi", "خروج", "إيقاف", "إنهاء", "إغلاق", "مغادرة", "تصغير"};

	private FullscreenRule() {
	}

	static Button of(@Nullable CharSequence label) {
		if ((label == null) || (label.length() > 48)) return Button.NONE;
		var s = label.toString().toLowerCase(Locale.ROOT);
		if (!any(s, FULL)) return Button.NONE;
		return any(s, LEAVE) ? Button.EXIT : Button.ENTER;
	}

	private static boolean any(String s, String[] words) {
		for (var w : words) if (s.contains(w)) return true;
		return false;
	}
}
