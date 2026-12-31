package me.aap.fermata.auto;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RaosAutoTest {
	@Test
	public void fullscreenLabels() {
		for (var s : new String[]{"Enter full screen", "Enter fullscreen", "Full screen", "ملء الشاشة",
				"تشغيل وضع ملء الشاشة"}) assertEquals(s, FullscreenRule.Button.ENTER, FullscreenRule.of(s));
		for (var s : new String[]{"Exit full screen", "Exit fullscreen", "الخروج من وضع ملء الشاشة",
				"إيقاف وضع ملء الشاشة"})
			assertEquals(s, FullscreenRule.Button.EXIT, FullscreenRule.of(s));
		for (var s : new String[]{null, "", "Play", "Search",
				"A video about why the full screen of a television is wider than you think"})
			assertEquals(FullscreenRule.Button.NONE, FullscreenRule.of(s));
	}

	@Test
	public void oldListGetsNetflixAndLosesChrome() {
		assertArrayEquals(new String[]{"com.google.android.youtube", "com.netflix.mediaclient", "x#y"},
				CarApps.upgrade(new String[]{"com.google.android.youtube", "com.android.chrome#a.B", "x#y"}));
		assertArrayEquals(new String[]{"com.netflix.mediaclient"}, CarApps.upgrade(new String[0]));
		assertArrayEquals(new String[]{"a", "com.netflix.mediaclient#z"},
				CarApps.upgrade(new String[]{"a", "com.netflix.mediaclient#z"}));
		assertFalse(CarApps.isApp("com.android.chrome.beta", "com.android.chrome"));
	}

	@Test
	public void newerVersions() {
		assertTrue(SelfInstall.isNewer("2.5.1", "2.5.0"));
		assertTrue(SelfInstall.isNewer("2.10.0", "2.9.1"));
		assertTrue(SelfInstall.isNewer("3", "2.9.1"));
		assertFalse(SelfInstall.isNewer("2.5.0", "2.5.0"));
		assertFalse(SelfInstall.isNewer("2.4.9", "2.5.0"));
		assertFalse(SelfInstall.isNewer("(latest)", "2.5.0"));
	}
}
