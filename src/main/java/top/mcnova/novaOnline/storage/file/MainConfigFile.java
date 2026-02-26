package top.mcnova.novaOnline.storage.file;

import cc.carm.lib.configuration.Configuration;
import cc.carm.lib.configuration.annotation.HeaderComments;
import cc.carm.lib.configuration.value.standard.ConfiguredList;
import cc.carm.lib.configuration.value.standard.ConfiguredValue;
import cc.carm.lib.configuration.value.text.ConfiguredText;

@HeaderComments({"NovaOnline 主配置文件"})
public class MainConfigFile implements Configuration {
    @HeaderComments({"配置文件版本，请勿修改"})
    public static final ConfiguredValue<Integer> Config_Version = ConfiguredValue.of(1);
    @HeaderComments({"调试模式，开启后将会输出更多调试信息"})
    public static final ConfiguredValue<Boolean> Debug_Mode = ConfiguredValue.of(true);
    @HeaderComments({"数据源的名称，使用MineSQL作为依赖"})
    public static final ConfiguredValue<String> Database_Name = ConfiguredValue.of("nova_online_database");
    @HeaderComments({"数据表前缀"})
    public static final ConfiguredValue<String> Table_Prefix = ConfiguredValue.of("nova_online_");
    @HeaderComments({"内置服务器的端口"})
    public static final ConfiguredValue<Integer> Server_Port = ConfiguredValue.of(7070);
    @HeaderComments({"是否开启死亡掉落"})
    public static final ConfiguredValue<Boolean> Enable_Death_Drop = ConfiguredValue.of(false);
    @HeaderComments({"游玩服务器多久之后死亡掉落"})
    public static final ConfiguredValue<Long> Death_Drop_After = ConfiguredValue.of(24 * 60 * 60L);
    @HeaderComments({"是否开启tpa限制"})
    public static final ConfiguredValue<Boolean> Enable_Tpa_Limit = ConfiguredValue.of(true);
    @HeaderComments({"游玩服务器多久之后才能使用/tpa"})
    public static final ConfiguredValue<Long> Use_Tpa_After = ConfiguredValue.of(12 * 60 * 60L);
    @HeaderComments({"是否开启新年倒计时"})
    public static final ConfiguredValue<Boolean> Enable_New_Year_Countdown = ConfiguredValue.of(false);

    public static class Menu implements Configuration {
        @HeaderComments({"在线奖励菜单的标题"})
        public static final ConfiguredValue<String> Menu_Title = ConfiguredValue.of("<#27ae60><bold>在线奖励");
        @HeaderComments({"在线奖励菜单的行数（大小）"})
        public static final ConfiguredValue<Integer> Menu_Rows = ConfiguredValue.of(6);
    }

    @HeaderComments({"命令配置"})
    public static class Commands implements Configuration {
        public static final ConfiguredList<String> Show_Online_Time = ConfiguredList.of("online", "onlinetime");
        public static final ConfiguredList<String> Show_Online_Time_Top = ConfiguredList.of("onlinetop", "toponline");
        public static final ConfiguredList<String> Open_Online_Reward_Menu = ConfiguredList.of("onlinereward", "rewardmenu");
        public static final ConfiguredList<String> Reload_Config = ConfiguredList.of("novaonlinereload");
    }
}
