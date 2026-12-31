package top.mcnova.novaOnline.api.model;

import java.util.UUID;

public class PlayerOnlineStatResponse {
    private final UUID uuid;
    private final String name;
    private final long dailyTime;
    private final long weeklyTime;
    private final long monthlyTime;
    private final long yearlyTime;

    public PlayerOnlineStatResponse(UUID uuid, String name, long dailyTime, long weeklyTime, long monthlyTime, long yearlyTime) {
        this.uuid = uuid;
        this.name = name;
        this.dailyTime = dailyTime;
        this.weeklyTime = weeklyTime;
        this.monthlyTime = monthlyTime;
        this.yearlyTime = yearlyTime;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getName() {
        return name;
    }

    public long getDailyTime() {
        return dailyTime;
    }

    public long getWeeklyTime() {
        return weeklyTime;
    }

    public long getMonthlyTime() {
        return monthlyTime;
    }

    public long getYearlyTime() {
        return yearlyTime;
    }
}
