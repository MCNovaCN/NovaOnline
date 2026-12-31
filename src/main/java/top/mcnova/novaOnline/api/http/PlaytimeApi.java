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
import top.mcnova.novaOnline.manager.PlayerNames;
import top.mcnova.novaOnline.storage.file.MainConfigFile;
import top.mcnova.novaOnline.util.Logger;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

public class PlaytimeApi {
    private final PlayerDataManager playerDataManager;
    private final Executor mainThread;
    private final PlayerNames names;
    private final Semaphore requests = new Semaphore(32);
    private Javalin app;

    public PlaytimeApi(Main plugin) {
        playerDataManager = plugin.getPlayerDataManager();
        names = plugin.getPlayerNames();
        mainThread = plugin.getServer().getScheduler().getMainThreadExecutor(plugin);
        restart();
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
            try {
                app.stop();
            } catch (RuntimeException e) {
                Logger.error("关闭 HTTP 服务失败", e);
            } finally {
                app = null;
            }
        }
    }

    public boolean restart() {
        if (app != null && app.port() == MainConfigFile.Server_Port.getOrDefault()) {
            return true;
        }
        stop();
        try {
            createAndStartServer();
            return true;
        } catch (RuntimeException e) {
            Logger.error("HTTP 服务启动失败，在线计时和奖励功能将继续运行", e);
            stop();
            return false;
        }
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
        respondTop(ctx, PlayerDataManager.TimeRange.TOTAL);
    }

    private void getTopPlayTimes(Context ctx) {
        String rangeText = ctx.pathParam("range");
        PlayerDataManager.TimeRange range = PlayerDataManager.TimeRange.parse(rangeText);
        if (range == null) {
            ctx.status(400).json(new ApiResponse(false, "无效的排行榜范围: " + rangeText));
            return;
        }
        respondTop(ctx, range);
    }

    private void respondTop(Context ctx, PlayerDataManager.TimeRange range) {
        int limit = getLimit(ctx);
        respond(ctx, () -> playerDataManager.getTopPlayTimes(limit, range)
                .thenApplyAsync(result -> new TopPlayTimesResponse(result, range, names), mainThread));
    }

    private void getPlayerPlayTime(Context ctx) {
        UUID uuid;
        try {
            uuid = UUID.fromString(ctx.pathParam("uuid"));
        } catch (IllegalArgumentException e) {
            ctx.status(400).json(new ApiResponse(false, "无效的玩家UUID"));
            return;
        }

        respond(ctx, () -> playerDataManager.getStats(uuid).thenApplyAsync(stats ->
                new PlayerOnlineStatResponse(uuid, names.lookup(uuid), stats.daily(), stats.weekly(), stats.monthly(), stats.yearly()),
                mainThread));
    }

    private void respond(Context ctx, Supplier<CompletableFuture<?>> query) {
        ctx.future(() -> {
            if (!requests.tryAcquire()) {
                busy(ctx);
                return CompletableFuture.completedFuture(null);
            }
            try {
                return query.get().thenAcceptAsync(result -> ctx.json(new ApiResponse(true, result)))
                        .exceptionally(error -> {
                            if (error instanceof RejectedExecutionException || error.getCause() instanceof RejectedExecutionException) {
                                busy(ctx);
                            } else {
                                Logger.error("查询在线时间失败", error);
                                ctx.status(500).json(new ApiResponse(false, "查询在线时间失败"));
                            }
                            return null;
                        }).whenComplete((value, failure) -> requests.release());
            } catch (RuntimeException e) {
                requests.release();
                throw e;
            }
        });
    }

    private void busy(Context ctx) {
        ctx.header("Retry-After", "2").status(503).json(new ApiResponse(false, "服务繁忙，请稍后重试"));
    }
}
