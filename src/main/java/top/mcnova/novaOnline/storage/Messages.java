package top.mcnova.novaOnline.storage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;

import static top.mcnova.novaOnline.util.Components.mm;

public enum Messages {

    PluginEnable("<green>插件已开启"),
    PluginDisable("<yellow>插件已关闭"),
    DatabaseConnectSuccessful("<green>数据库连接成功"),
    TableCreateSuccessful("<green>创建数据表成功"),
    DatabaseConnectFailed("<red>数据库连接失败，请检查配置文件"),
    CommandCantRunInConsole("%prefix% <red>该命令不能在控制台执行", "command"),
    NoPermissionToExecuteCommand("%prefix% <red>你没有执行此命令的权限", "command"),
    ExecuteSuccessful("%prefix% <green>命令执行成功", "command"),
    DeathDropTip("%prefix% <red>你的在线时间超过了 <gold>24 <red>小时，死亡会掉落物品，下次小心点哦~"),
    LocalIp("%prefix% <yellow>请使用mcnova.top进入服务器，然后再领取在线奖励<br><red>温馨提示：请不要尝试使用假人领取在线奖励！"),
    TotalTimeNotCached("<red>出现错误，请重试。","tpa_limit"),
    NewPlayerCantTpaOldPlayer("<red>你暂时还不能tpa <aqua><target><gray>，<red>原因：总在线时间小于 <gold>12 <red>小时<br><aqua>你的总在线时长是：<gold><total_time><gray>，<aqua>你还需要再玩 <gold><need_time> <aqua>才能tpa <target><br><green>温馨提示<gray>：<green>你可以tpa总在线时长小于 <gold>12 <green>小时的玩家", "tpa_limit"),
    NewPlayerCantTpaHereOldPlayer("<red>你暂时还不能tpahere <aqua><target><gray>，<red>原因：总在线时间小于 <gold>12 <red>小时<br><aqua>你的总在线时长是：<gold><total_time><gray>，<aqua>你还需要再玩 <gold><need_time> <aqua>才能tpahere <target><br><green>温馨提示<gray>：<green>你可以tpahere总在线时长小于 <gold>12 <green>小时的玩家", "tpa_limit"),
    OldPlayerCantTpaNewPlayer("<red>你暂时还不能tpa <aqua><target><gray>，<red>原因：<target> 的总在线时间小于 <gold>12 <red>小时<br><aqua>他的总在线时长是：<gold><total_time><gray>，<aqua>他还需要再玩 <gold><need_time> <aqua>才能被tpa<br><green>温馨提示<gray>：<green>你可以tpa总在线时长超过 <gold>12 <green>小时的玩家", "tpa_limit"),
    OldPlayerCantTpaHereNewPlayer("<red>你暂时还不能tpahere <aqua><target><gray>，<red>原因：<target> 的总在线时间小于 <gold>12 <red>小时<br><aqua>他的总在线时长是：<gold><total_time><gray>，<aqua>他还需要再玩 <gold><need_time> <aqua>才能被tpahere<br><green>温馨提示<gray>：<green>你可以tpahere总在线时长超过 <gold>12 <green>小时的玩家", "tpa_limit"),
    ReloadPluginSuccessful("%prefix% <green>插件配置重载成功", "command");

    private String message;
    private final String configPath;

    Messages(String message) {
        this(message, "general");
    }

    Messages(String message, String parentSection) {
        this.message = message;
        char delimiter = '_';
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < name().length(); i++) {
            char c = name().charAt(i);
            if (Character.isUpperCase(c) && i != 0) {
                sb.append(delimiter);
            }
            sb.append(c);
        }

        String snake_case = sb.toString().toLowerCase();
        this.configPath = parentSection.isEmpty() ? snake_case : parentSection + "." + snake_case;
    }


    public void setMessage(String message) {
        this.message = message;
    }

    public String getPath() {
        return configPath;
    }

    public String getRawMessage() {
        return message;
    }

    public Component getMessage() {
        return mm(message);
    }

    public Component get(TagResolver... resolvers) {
        return mm(message, resolvers);
    }

    public void send(CommandSender sender, TagResolver... resolvers) {
        sender.sendMessage(get(resolvers));
    }

}
