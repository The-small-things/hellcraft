package net.thesmallthings.hellcraft.holiday;

import org.jetbrains.annotations.Nullable;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.Locale;

/**
 * The days Hell's monsters dress up for (looks only: client holiday/HolidayLayer draws the accessory on each head). Each
 * holiday has a window of dates and the accessories worn in it (by name: the bones of tools/art/holiday.py), one picked per
 * monster; an accessory named twice is worn twice as often. Checked in this order, so April Fools' Day wins over Easter.
 */
public enum Holiday {
	NEW_YEAR("New Year", "29 December to 2 January", "party_hat"),
	VALENTINES("Valentine's Day", "12 to 15 February", "heart_band"),
	ST_PATRICKS("St Patrick's Day", "16 to 18 March", "top_hat"),
	APRIL_FOOLS("April Fools' Day", "1 April", "propeller_cap"),
	EASTER("Easter", "Good Friday to Easter Monday", "bunny_ears"),
	HALLOWEEN("Halloween", "25 October to 1 November", "witch_hat", "pumpkin"),
	CHRISTMAS("Christmas", "18 to 28 December", "santa_hat", "santa_hat", "antlers");

	/** The holiday's name, for players. */
	public final String title;
	/** When it is, for players. */
	public final String when;
	public final String[] accessories;

	Holiday(String title, String when, String... accessories) {
		this.title = title;
		this.when = when;
		this.accessories = accessories;
	}

	/** Its name in commands and on the wire ("christmas"). */
	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	@Nullable
	public static Holiday byId(String id) {
		for (Holiday h : values()) {
			if (h.id().equalsIgnoreCase(id)) {
				return h;
			}
		}
		return null;
	}

	/** Whether this holiday falls on the date. */
	public boolean on(LocalDate date) {
		MonthDay d = MonthDay.from(date);
		return switch (this) {
			case NEW_YEAR -> !d.isBefore(MonthDay.of(12, 29)) || !d.isAfter(MonthDay.of(1, 2));
			case VALENTINES -> between(d, 2, 12, 2, 15);
			case ST_PATRICKS -> between(d, 3, 16, 3, 18);
			case APRIL_FOOLS -> d.equals(MonthDay.of(4, 1));
			case EASTER -> {
				LocalDate sunday = easter(date.getYear());
				yield !date.isBefore(sunday.minusDays(2)) && !date.isAfter(sunday.plusDays(1));
			}
			case HALLOWEEN -> between(d, 10, 25, 11, 1);
			case CHRISTMAS -> between(d, 12, 18, 12, 28);
		};
	}

	private static boolean between(MonthDay d, int m0, int d0, int m1, int d1) {
		return !d.isBefore(MonthDay.of(m0, d0)) && !d.isAfter(MonthDay.of(m1, d1));
	}

	/** The holiday on this date, or null. */
	@Nullable
	public static Holiday of(LocalDate date) {
		for (Holiday h : values()) {
			if (h.on(date)) {
				return h;
			}
		}
		return null;
	}

	/** Easter Sunday in the Gregorian calendar (the anonymous algorithm, after Meeus). */
	public static LocalDate easter(int year) {
		int a = year % 19;
		int b = year / 100;
		int c = year % 100;
		int d = b / 4;
		int e = b % 4;
		int f = (b + 8) / 25;
		int g = (b - f + 1) / 3;
		int h = (19 * a + b - d - g + 15) % 30;
		int i = c / 4;
		int k = c % 4;
		int l = (32 + 2 * e + 2 * i - h - k) % 7;
		int m = (a + 11 * h + 22 * l) / 451;
		int month = (h + l - 7 * m + 114) / 31;
		int day = (h + l - 7 * m + 114) % 31 + 1;
		return LocalDate.of(year, month, day);
	}

	/** Checks the calendar against known dates (/hellcraft debug test holiday and the smoke test). */
	public static String selfTest() {
		StringBuilder bad = new StringBuilder();
		int[][] easters = {{2024, 3, 31}, {2025, 4, 20}, {2026, 4, 5}, {2027, 3, 28}, {2038, 4, 25}, {2285, 3, 22}};
		for (int[] e : easters) {
			LocalDate got = easter(e[0]);
			if (!got.equals(LocalDate.of(e[0], e[1], e[2]))) {
				bad.append(" Easter ").append(e[0]).append(" came out ").append(got).append(';');
			}
		}
		Object[][] days = {
				{LocalDate.of(2026, 12, 25), CHRISTMAS}, {LocalDate.of(2026, 12, 18), CHRISTMAS}, {LocalDate.of(2026, 12, 31), NEW_YEAR},
				{LocalDate.of(2027, 1, 1), NEW_YEAR}, {LocalDate.of(2027, 1, 3), null}, {LocalDate.of(2027, 2, 14), VALENTINES},
				{LocalDate.of(2027, 3, 17), ST_PATRICKS}, {LocalDate.of(2027, 3, 26), EASTER}, {LocalDate.of(2027, 3, 29), EASTER},
				{LocalDate.of(2027, 3, 30), null}, {LocalDate.of(2027, 4, 1), APRIL_FOOLS}, {LocalDate.of(2027, 10, 31), HALLOWEEN},
				{LocalDate.of(2027, 11, 2), null}, {LocalDate.of(2027, 7, 1), null},
				// Easter 2018 was 1 April: the jokes win the day
				{LocalDate.of(2018, 4, 1), APRIL_FOOLS}, {LocalDate.of(2018, 4, 2), EASTER}};
		for (Object[] t : days) {
			Holiday got = of((LocalDate) t[0]);
			if (got != t[1]) {
				bad.append(' ').append(t[0]).append(" came out ").append(got).append(" (wanted ").append(t[1]).append(");");
			}
		}
		for (Holiday h : values()) {
			if (h.accessories.length == 0) {
				bad.append(' ').append(h.id()).append(" wears nothing;");
			}
		}
		return bad.isEmpty() ? "Holiday test OK: " + values().length + " holidays, Easter and every window as expected"
				: "Holiday test FAILED:" + bad;
	}
}
