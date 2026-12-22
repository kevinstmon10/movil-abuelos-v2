package org.abueloos.os;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.List;

/** Plain-JVM checks for the family panel's rules (FamilyRules): the secret number and the contacts kept on the phone. */
public final class FamilyRulesSelfTest {
    private static int failures = 0;

    public static void main(String[] args) {
        secretNumber();
        contactNames();
        contactPhones();
        contactOrder();
        medicines();
        weeklyRestart();
        storage();
        kidRules();
        if (failures > 0) {
            System.out.println("FAMILY RULES SELFTEST FAILED: " + failures);
            System.exit(1);
        }
        System.out.println("FAMILY RULES SELFTEST OK");
    }

    private static void secretNumber() {
        String record = FamilyRules.newPinRecord("1234", new SecureRandom());
        check("pin right", FamilyRules.pinMatches(record, "1234"));
        check("pin wrong", !FamilyRules.pinMatches(record, "1235"));
        check("pin damaged record", !FamilyRules.pinMatches("v1:x", "1234"));
        check("pin not 4 digits", FamilyRules.newPinRecord("12a4", new SecureRandom()) == null);
        check("lock 1 = 5 min", FamilyRules.lockoutMs(1) == 5 * 60_000L);
        check("lock 2 = 10 min", FamilyRules.lockoutMs(2) == 10 * 60_000L);
        check("lock capped at 24 h", FamilyRules.lockoutMs(50) == 24 * 3_600_000L);
    }

    private static void contactNames() {
        check("name trimmed", "Ana María".equals(FamilyRules.cleanContactName("  Ana   María ")));
        check("name empty", FamilyRules.cleanContactName("   ") == null);
        check("name null", FamilyRules.cleanContactName(null) == null);
        check("name 40 ok", FamilyRules.cleanContactName("a".repeat(40)) != null);
        check("name 41 refused", FamilyRules.cleanContactName("a".repeat(41)) == null);
        check("name control refused", FamilyRules.cleanContactName("Ana\u0007") == null);
    }

    private static void contactPhones() {
        check("phone spaces", "600123456".equals(FamilyRules.cleanContactPhone("600 12 34 56")));
        check("phone dashes and brackets", "+34600123456".equals(FamilyRules.cleanContactPhone("+34 (600) 123-456")));
        check("phone 00 becomes +", "+34600123456".equals(FamilyRules.cleanContactPhone("0034 600 123 456")));
        check("phone short 112", "112".equals(FamilyRules.cleanContactPhone("112")));
        check("phone too short", FamilyRules.cleanContactPhone("12") == null);
        check("phone too long", FamilyRules.cleanContactPhone("1234567890123456") == null);
        check("phone letters", FamilyRules.cleanContactPhone("600ABC456") == null);
        check("phone plus in middle", FamilyRules.cleanContactPhone("600+123") == null);
        check("phone empty", FamilyRules.cleanContactPhone("") == null);
    }

    private static void contactOrder() {
        List<String> list = Arrays.asList("a", "b", "c");
        check("move up", FamilyRules.movedOneStep(list, 1, -1).equals(Arrays.asList("b", "a", "c")));
        check("move down", FamilyRules.movedOneStep(list, 1, 1).equals(Arrays.asList("a", "c", "b")));
        check("first cannot go up", FamilyRules.movedOneStep(list, 0, -1).equals(list));
        check("last cannot go down", FamilyRules.movedOneStep(list, 2, 1).equals(list));
        check("bad index unchanged", FamilyRules.movedOneStep(list, 7, 1).equals(list));
        check("original untouched", list.equals(Arrays.asList("a", "b", "c")));
    }

    private static void medicines() {
        check("title trimmed", "Pastilla de la tensión".equals(FamilyRules.cleanMedicineTitle(" Pastilla de la  tensión ")));
        check("title empty", FamilyRules.cleanMedicineTitle("") == null);
        check("title 41 refused", FamilyRules.cleanMedicineTitle("a".repeat(41)) == null);
        check("time padded", "08:05".equals(FamilyRules.timeHm(8, 5)));
        check("time last minute", "23:59".equals(FamilyRules.timeHm(23, 59)));
        check("time midnight", "00:00".equals(FamilyRules.timeHm(0, 0)));
        check("time hour 24", FamilyRules.timeHm(24, 0) == null);
        check("time minute 60", FamilyRules.timeHm(10, 60) == null);
        check("time negative", FamilyRules.timeHm(-1, 0) == null);
    }

    private static void kidRules() {
        check("21:30 parsed", FamilyRules.minutesOfDay("21:30") == 1290);
        check("bad time", FamilyRules.minutesOfDay("25:00") == -1 && FamilyRules.minutesOfDay("9:00") == -1);
        int bedFrom = 21 * 60, bedTo = 7 * 60;
        check("bed 23:00 inside", FamilyRules.inWindow(23 * 60, bedFrom, bedTo));
        check("bed 06:59 inside", FamilyRules.inWindow(6 * 60 + 59, bedFrom, bedTo));
        check("bed 07:00 outside", !FamilyRules.inWindow(7 * 60, bedFrom, bedTo));
        check("bed 20:59 outside", !FamilyRules.inWindow(20 * 60 + 59, bedFrom, bedTo));
        check("school 10:00 inside", FamilyRules.inWindow(600, 480, 840));
        check("school 14:00 outside", !FamilyRules.inWindow(840, 480, 840));
        check("equal ends never", !FamilyRules.inWindow(600, 600, 600));
        check("dark on", FamilyRules.darkNow("on", 720, bedFrom, bedTo));
        check("dark off", !FamilyRules.darkNow("off", 23 * 60, bedFrom, bedTo));
        check("dark auto night", FamilyRules.darkNow("auto", 23 * 60, bedFrom, bedTo));
        check("dark auto day", !FamilyRules.darkNow("auto", 720, bedFrom, bedTo));
        int R = FamilyRules.EVENT_RESUMED, P = FamilyRules.EVENT_PAUSED, OFF = FamilyRules.EVENT_SCREEN_OFF;
        java.util.Map<String, Long> m = FamilyRules.foregroundMs(
                new long[]{0, 100, 100, 250, 300, 400},
                new String[]{"tik", "tik", "yt", "yt", "tik", "tik"},
                new int[]{R, P, R, P, R, OFF}, 1000);
        check("tik two sessions", m.get("tik") == 200L);
        check("yt one session", m.get("yt") == 150L);
        java.util.Map<String, Long> open = FamilyRules.foregroundMs(
                new long[]{500}, new String[]{"tik"}, new int[]{R}, 800);
        check("open app counts to now", open.get("tik") == 300L);
        java.util.Map<String, Long> swap = FamilyRules.foregroundMs(
                new long[]{0, 100}, new String[]{"a", "b"}, new int[]{R, R}, 150);
        check("resume of other closes", swap.get("a") == 100L && swap.get("b") == 50L);
        check("limit reached", FamilyRules.limitReached(30 * 60_000L, 30));
        check("limit not reached", !FamilyRules.limitReached(29 * 60_000L, 30));
        check("no limit", !FamilyRules.limitReached(999 * 60_000L, 0));
    }

    private static void storage() {
        long gb = 1024L * 1024 * 1024;
        check("1 GB of 64 is low", FamilyRules.lowStorage(gb, 64 * gb));
        check("5 GB of 119 is low", FamilyRules.lowStorage(5 * gb, 119 * gb));
        check("100 GB of 119 is fine", !FamilyRules.lowStorage(100 * gb, 119 * gb));
        check("3 GB of 16 is fine", !FamilyRules.lowStorage(3 * gb, 16 * gb));
    }

    private static void weeklyRestart() {
        long day = 24L * 60 * 60_000L;
        check("restart after 6 days at 03:30", FamilyRules.weeklyRestartDue(6 * day, 3, 30));
        check("restart at 03:59", FamilyRules.weeklyRestartDue(9 * day, 3, 59));
        check("no restart at 03:29", !FamilyRules.weeklyRestartDue(9 * day, 3, 29));
        check("no restart at 04:00", !FamilyRules.weeklyRestartDue(9 * day, 4, 0));
        check("no restart in the day", !FamilyRules.weeklyRestartDue(9 * day, 15, 40));
        check("no restart after 5 days", !FamilyRules.weeklyRestartDue(6 * day - 1, 3, 40));
        check("medicine 03:15 blocks", FamilyRules.medicineNearRestart("03:15"));
        check("medicine 04:50 blocks", FamilyRules.medicineNearRestart("04:50"));
        check("medicine 08:00 fine", !FamilyRules.medicineNearRestart("08:00"));
        check("medicine 13:00 fine", !FamilyRules.medicineNearRestart("13:00"));
        check("no time fine", !FamilyRules.medicineNearRestart(null));
    }

    private static void check(String name, boolean ok) {
        if (!ok) {
            failures++;
            System.out.println("FAIL " + name);
        }
    }
}
