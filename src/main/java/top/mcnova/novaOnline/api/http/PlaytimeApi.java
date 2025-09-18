package top.mcnova.novaOnline.api.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.json.JavalinJackson;
import io.javalin.json.JsonMapper;
import io.javalin.plugin.bundled.CorsPluginConfig;
import org.apache.logging.log4j.LogManager;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.api.model.ApiResponse;
import top.mcnova.novaOnline.api.model.PlayerOnlineStatResponse;
import top.mcnova.novaOnline.api.model.TopPlayTimesResponse;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Date;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static top.mcnova.novaOnline.util.Components.mm;

public class PlaytimeApi {
    private static final org.apache.logging.log4j.Logger log = LogManager.getLogger(PlaytimeApi.class);
    private final Main plugin;
    private final PlayerDataManager playerDataManager;
    private Javalin app;

    public PlaytimeApi(Main plugin) {
        this.plugin = plugin;
        playerDataManager = plugin.getPlayerDataManager();

        createAndStartServer();
    }

    private void createAndStartServer() {
        app = Javalin.create(config -> {
            config.jsonMapper(new JavalinJackson());
            config.bundledPlugins.enableCors(cors -> {
                cors.addRule(CorsPluginConfig.CorsRule::anyHost);
            });
        });

        app.events(event -> {
            event.serverStartFailed(() -> {
                Logger.error("<red>HTTP服务器启动失败，端口可能被占用");
            });
            event.serverStopped(() -> {
                Logger.info("<green>WEB服务器已关闭");
            });
        });

        setupRoutes();
        app.start(MainConfigFile.Server_Port.getOrDefault());
        Logger.info("<green>WEB服务器运行在：<gold>http://localhost:{}", app.port());
    }

    public void stop() {
        if (app != null) {
            app.stop();
        }
    }

    public void restart() {
        stop();
        createAndStartServer(); // Create a fresh instance
    }

    private void setupRoutes() {
        // 获取排行榜
        app.get("/api/playtime/top", this::getTotalTopPlayTimes);
        app.get("/api/playtime/top/{range}", this::getTopPlayTimes);
        app.get("/api/playtime/top/day", this::getTopPlayTimes);

        // 获取单个玩家数据
        app.get("/api/playtime/player/{uuid}", this::getPlayerPlayTime);
    }


    private void getTotalTopPlayTimes(Context ctx) {
        Logger.debug("收到请求：获取排行榜");
        int limit = ctx.queryParamAsClass("limit", Integer.class).getOrDefault(10);
//        Date date = ctx.queryParamAsClass("date", Date.class).getOrDefault(new Date());
        Logger.debug("处理请求，limit={}", limit);

        ctx.future(() -> playerDataManager.getTopPlayTimes(limit, PlayerDataManager.TimeRange.TOTAL)
                .thenAccept(result -> {
                    Logger.debug("成功返回排行榜数据，记录数: {}", result.size());
                    ctx.json(new ApiResponse(true, new TopPlayTimesResponse(result, PlayerDataManager.TimeRange.TOTAL)));
                })
                .exceptionally(e -> {
                    Logger.error("<red>获取排行榜失败", e);
                    return null;
//                    return new ApiResponse(false, e.getMessage());
                }));
    }

    private void getTopPlayTimes(Context ctx) {
        Logger.debug("收到请求：获取排行榜");

        PlayerDataManager.TimeRange range = PlayerDataManager.TimeRange.fromString(ctx.pathParamAsClass("range", String.class).get());
        int limit = ctx.queryParamAsClass("limit", Integer.class).getOrDefault(10);

        Logger.debug("处理请求，limit={}", limit);

        ctx.future(() -> playerDataManager.getTopPlayTimes(limit, range)
                .thenAccept(result -> {
                    Logger.debug("成功返回排行榜数据，记录数: {}", result.size());
                    ctx.json(new ApiResponse(true, new TopPlayTimesResponse(result, range)));
                })
                .exceptionally(e -> {
                    Logger.error("<red>获取排行榜失败", e);
                    return null;
//                    return new ApiResponse(false, e.getMessage());
                }));
    }

    private void getPlayerPlayTime(Context ctx) {
        UUID uuid = UUID.fromString(ctx.pathParamAsClass("uuid", String.class).get());
//        LocalDate date = ctx.queryParamAsClass("date", LocalDate.class).getOrDefault(LocalDate.now());
        long startTime = System.currentTimeMillis(); // 记录开始时间

        CompletableFuture<Long> dailyFuture = playerDataManager.getDailyPlayTime(uuid);
        CompletableFuture<Long> weeklyFuture = playerDataManager.getWeeklyPlayTime(uuid);
        CompletableFuture<Long> monthlyFuture = playerDataManager.getMonthlyPlayTime(uuid);
        CompletableFuture<Long> yearlyFuture = playerDataManager.getYearlyPlayTime(uuid);

        ctx.future(() -> CompletableFuture.allOf(dailyFuture, weeklyFuture, monthlyFuture, yearlyFuture).thenRun(() -> {
            long queryTime = System.currentTimeMillis() - startTime; // 计算耗时
            Logger.debug("SQL查询耗时: " + queryTime + "ms");
            ctx.json(new ApiResponse(true, new PlayerOnlineStatResponse(uuid, dailyFuture.join(), weeklyFuture.join(), monthlyFuture.join(), yearlyFuture.join())));
        }).exceptionally(e -> {
            plugin.getSLF4JLogger().error("查询在线时间失败", e);
            return null;
        }));

    }


}
