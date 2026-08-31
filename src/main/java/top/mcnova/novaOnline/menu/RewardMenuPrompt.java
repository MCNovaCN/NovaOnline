package top.mcnova.novaOnline.menu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import top.mcnova.novaOnline.storage.Messages;
import top.mcnova.novaOnline.storage.file.MainConfigFile;

/**
 * 生成「点击打开在线奖励菜单」的消息组件，公告按钮与领取提醒共用。
 */
public final class RewardMenuPrompt {

    private RewardMenuPrompt() {
    }

    /**
     * 给消息挂上点击打开奖励菜单的事件，命令取自 config.yml 里配置的第一个别名。
     */
    public static Component clickable(Component message) {
        return message
                .clickEvent(ClickEvent.runCommand("/" + MainConfigFile.Commands.Open_Online_Reward_Menu.getFirst()))
                .hoverEvent(HoverEvent.showText(Messages.RewardMenuButtonHover.getMessage()));
    }

    /**
     * 追加在全服公告末尾的「我也要领」按钮。
     */
    public static Component button() {
        return clickable(Messages.RewardMenuButton.getMessage());
    }
}
