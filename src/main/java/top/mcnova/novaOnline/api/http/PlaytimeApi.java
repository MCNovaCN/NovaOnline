package top.mcnova.novaOnline.api.http;

import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.json.JavalinJackson;
import io.javalin.plugin.bundled.CorsPluginConfig;
import top.mcnova.novaOnline.Main;
import top.mcnova.novaOnline.api.model.ApiResponse;
import top.mcnova.novaOnline.api.model.PlayerOnlineStatResponse;
import top.mcnova.novaOnline.api.model.TopPlayTimesResponse;
import top.mcnova.novaOnline.manager.PlayerDataManager;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class PlaytimeApi {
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
            event.serverStartFailed(() -> Logger.error("<red>HTTP服务器启动失败，端口可能被占用"));
            event.serverStopped(() -> Logger.info("<green>WEB服务器已关闭"));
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
        createAndStartServer();
    }

    private void setupRoutes() {
        // 获取排行榜
        app.get("/api/playtime/top", this::getTotalTopPlayTimes);
        app.get("/api/playtime/top/{range}", this::getTopPlayTimes);

        // 获取单个玩家数据
        app.get("/api/playtime/player/{uuid}", this::getPlayerPlayTime);
    }

    private int getLimit(Context ctx) {
        int limit = ctx.queryParamAsClass("limit", Integer.class).getOrDefault(10);
        return Math.min(Math.max(limit, 1), 100);
    }

    private void getTotalTopPlayTimes(Context ctx) {
        Logger.debug("收到请求：获取排行榜");
        int limit = getLimit(ctx);
        Logger.debug("处理请求，limit={}", limit);

        ctx.future(() -> playerDataManager.getTopPlayTimes(limit, PlayerDataManager.TimeRange.TOTAL)
                .thenAccept(result -> {
                    Logger.debug("成功返回排行榜数据，记录数: {}", result.size());
                    ctx.json(new ApiResponse(true, new TopPlayTimesResponse(result, PlayerDataManager.TimeRange.TOTAL)));
                })
                .exceptionally(e -> {
                    Logger.error("<red>获取排行榜失败", e);
                    ctx.status(500).json(new ApiResponse(false, "获取排行榜失败"));
                    return null;
                }));
    }

    private void getTopPlayTimes(Context ctx) {
        Logger.debug("收到请求：获取排行榜");

        String rangeText = ctx.pathParam("range");
        PlayerDataManager.TimeRange range = PlayerDataManager.TimeRange.parse(rangeText);
        if (range == null) {
            ctx.status(400).json(new ApiResponse(false, "无效的排行榜范围: " + rangeText));
            return;
        }
        int limit = getLimit(ctx);

        Logger.debug("处理请求，limit={}", limit);

        ctx.future(() -> playerDataManager.getTopPlayTimes(limit, range)
                .thenAccept(result -> {
                    Logger.debug("成功返回排行榜数据，记录数: {}", result.size());
                    ctx.json(new ApiResponse(true, new TopPlayTimesResponse(result, range)));
                })
                .exceptionally(e -> {
                    Logger.error("<red>获取排行榜失败", e);
                    ctx.status(500).json(new ApiResponse(false, "获取排行榜失败"));
                    return null;
                }));
    }

    private void getPlayerPlayTime(Context ctx) {
        UUID uuid;
        try {
            uuid = UUID.fromString(ctx.pathParam("uuid"));
        } catch (IllegalArgumentException e) {
            ctx.status(400).json(new ApiResponse(false, "无效的玩家UUID"));
            return;
        }

        long startTime = System.currentTimeMillis();

        CompletableFuture<Long> dailyFuture = playerDataManager.getDailyPlayTime(uuid);
        CompletableFuture<Long> weeklyFuture = playerDataManager.getWeeklyPlayTime(uuid);
        CompletableFuture<Long> monthlyFuture = playerDataManager.getMonthlyPlayTime(uuid);
        CompletableFuture<Long> yearlyFuture = playerDataManager.getYearlyPlayTime(uuid);

        ctx.future(() -> CompletableFuture.allOf(dailyFuture, weeklyFuture, monthlyFuture, yearlyFuture).thenRun(() -> {
            long queryTime = System.currentTimeMillis() - startTime;
            Logger.debug("SQL查询耗时: " + queryTime + "ms");
            ctx.json(new ApiResponse(true, new PlayerOnlineStatResponse(uuid, dailyFuture.join(), weeklyFuture.join(), monthlyFuture.join(), yearlyFuture.join())));
        }).exceptionally(e -> {
            plugin.getSLF4JLogger().error("查询在线时间失败", e);
            ctx.status(500).json(new ApiResponse(false, "查询在线时间失败"));
            return null;
        }));
    }
}
