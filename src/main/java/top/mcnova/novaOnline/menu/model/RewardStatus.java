package top.mcnova.novaOnline.menu.model;

/**
 * 奖励在菜单中的状态，同时决定 rewards.yml 里 status-text 与 actions 使用的键名。
 */
public enum RewardStatus {

    CAN_CLAIM("can-claim", "on-claim"),
    CANNOT_CLAIM("cannot-claim", "on-cannot-claim"),
    ALREADY_CLAIMED("already-claimed", "on-already-claimed"),
    NOT_STARTED("not-started", "on-not-started"),
    ENDED("ended", "on-ended");

    private final String statusTextKey;
    private final String actionKey;

    RewardStatus(String statusTextKey, String actionKey) {
        this.statusTextKey = statusTextKey;
        this.actionKey = actionKey;
    }

    public String statusTextKey() {
        return statusTextKey;
    }

    public String actionKey() {
        return actionKey;
    }

    public static RewardStatus byActionKey(String key) {
        for (RewardStatus status : values()) {
            if (status.actionKey.equals(key)) {
                return status;
            }
        }
        return null;
    }
}
