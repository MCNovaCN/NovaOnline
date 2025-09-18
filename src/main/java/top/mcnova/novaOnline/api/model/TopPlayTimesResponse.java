package top.mcnova.novaOnline.api.model;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import top.mcnova.novaOnline.manager.PlayerDataManager;

import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TopPlayTimesResponse {
    private final PlayerDataManager.TimeRange range;
    private final List<PlayerData> dataList = new LinkedList<>();

    public TopPlayTimesResponse(Map<UUID, Long> uuidTimeMap, PlayerDataManager.TimeRange range) {
        this.range = range;
        int rank = 1;
        for (Map.Entry<UUID, Long> entry : uuidTimeMap.entrySet()) {
            dataList.add(new PlayerData(rank++, entry));
        }
    }

    public static class PlayerData {
        private final int rank;
        private final UUID uuid;
        private final String name;
        private final long playTimes;

        public PlayerData(int rank, Map.Entry<UUID, Long> entry) {
            this.rank = rank;
            this.uuid = entry.getKey();
            this.name = Bukkit.getOfflinePlayer(uuid).getName();
            this.playTimes = entry.getValue();
        }

        public UUID getUuid() {
            return uuid;
        }

        public String getName() {
            return name;
        }

        public int getRank() {
            return rank;
        }

        public long getPlayTimes() {
            return playTimes;
        }
    }

    public PlayerDataManager.TimeRange getRange() {
        return range;
    }

    public List<PlayerData> getDataList() {
        return dataList;
    }
}
