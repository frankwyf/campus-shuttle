package app.shuttle;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Locale;
import java.util.regex.Pattern;

/** Bounded interpretation of supported relative dates and clock times. */
final class GoalTime {
    record Result(Long departure, Long arriveBy, String objective, String clarification) {}
    private static final Pattern CLOCK = Pattern.compile("(?<![0-9])([0-9]{1,2}):([0-9]{2})(?![0-9])");
    private final Clock clock;

    GoalTime(Clock clock) { this.clock = clock; }

    static String display(Long epoch, String zone) {
        if (epoch == null || zone == null) return null;
        try {
            return java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm XXX", Locale.ROOT)
                .format(java.time.Instant.ofEpochSecond(epoch).atZone(ZoneId.of(zone)));
        } catch (DateTimeException invalid) {
            return null;
        }
    }

    Result resolve(AssistantService.Question input, String query) {
        String text = java.text.Normalizer.normalize(query, java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        boolean tomorrow = text.contains("tomorrow") || text.contains("明天") || text.contains("明早") || text.contains("明日");
        boolean today = text.contains("today") || text.contains("今天") || text.contains("今日");
        boolean unsupportedDate = Pattern.compile("\\b(?:yesterday|tonight|next (?:week|month|monday|tuesday|wednesday|thursday|friday|saturday|sunday)|this (?:week|weekend|monday|tuesday|wednesday|thursday|friday|saturday|sunday))\\b").matcher(text).find()
            || text.contains("下周") || text.contains("下星期") || text.contains("昨天") || text.contains("今晚")
            || text.contains("来週") || text.contains("昨日") || text.contains("今夜") || text.contains("再来週")
            || Pattern.compile("星期[一二三四五六日天]|周[一二三四五六日天]|[月火水木金土日]曜日").matcher(text).find();
        boolean latest = text.contains("latest departure") || text.contains("最晚") || text.contains("最遅") || text.contains("最終出発") || text.contains("何時が最終");
        boolean fewest = text.contains("fewest transfers") || text.contains("少换乘") || text.contains("最少换乘") || text.contains("乗換最少");
        String objective = fewest ? "FEWEST_TRANSFERS" : "EARLIEST_ARRIVAL";
        boolean arrival = text.contains("arrive by") || text.contains("arrival before") ||
            text.contains("前到达") || text.contains("前从") || text.contains("到达") ||
            text.contains("までに") || text.contains("着");
        if (latest) return new Result(null, null, objective, "time");
        if (input.arriveBy() != null && input.originId() != null && input.destinationId() != null) {
            long now = clock.instant().getEpochSecond();
            long start = input.departure() == null ? now : input.departure();
            if (input.zone() == null || start < now || input.arriveBy() < start || input.arriveBy() > 4102444800L)
                return new Result(null, null, objective, "time");
            return new Result(start, input.arriveBy(), objective, null);
        }
        if (input.departure() != null && input.originId() != null && input.destinationId() != null && !arrival)
            return new Result(input.departure(), null, objective, null);
        if (unsupportedDate || (today && tomorrow)) return new Result(null, null, objective, "time");
        if (!today && !tomorrow) return new Result(null, null, objective, null);
        if (input.departure() != null || input.zone() == null) return new Result(null, null, objective, "zoneAndTime");
        var matcher = CLOCK.matcher(text);
        if (!matcher.find()) return new Result(null, null, objective, "time");
        int hour = Integer.parseInt(matcher.group(1)), minute = Integer.parseInt(matcher.group(2));
        if (matcher.find()) return new Result(null, null, objective, "time");
        try {
            var zone = ZoneId.of(input.zone());
            var date = clock.instant().atZone(zone).toLocalDate().plusDays(tomorrow ? 1 : 0);
            var local = date.atTime(LocalTime.of(hour, minute));
            var offsets = zone.getRules().getValidOffsets(local);
            if (offsets.size() != 1) return new Result(null, null, objective, "offset");
            long instant = local.toEpochSecond(offsets.getFirst());
            long now = clock.instant().getEpochSecond();
            if (instant < now) return new Result(null, null, objective, "time");
            long start = tomorrow ? date.atStartOfDay(zone).toEpochSecond() : now;
            return arrival ? new Result(start, instant, objective, null) : new Result(instant, null, objective, null);
        } catch (DateTimeException invalid) {
            return new Result(null, null, objective, "zoneAndTime");
        }
    }
}
