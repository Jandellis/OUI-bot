package database;

import bot.Config;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import discord4j.common.util.Snowflake;
import discord4j.core.GatewayDiscordClient;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.config.Property;
import reactor.core.publisher.Mono;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class DatabaseUtils {

    protected static final Logger logger = LogManager.getLogger("ouiBot");

    private static final String OWNER_ID = "292839877563908097";
    private static final String LEAK_LOGGER_NAME = "com.zaxxer.hikari.pool.ProxyLeakTask";
    private static final long LEAK_ALERT_COOLDOWN_MS = 5 * 60 * 1000; // max 1 DM per 5 min

    private static final DatabaseUtils INSTANCE = new DatabaseUtils();

    protected static volatile GatewayDiscordClient gateway;

    private final HikariDataSource dataSource;

    private DatabaseUtils() {
        String url = Config.getInstance().get("url");

        HikariConfig hc = new HikariConfig();
        hc.setPoolName("ouiBotPool");
        hc.setJdbcUrl(url);
        hc.setMaximumPoolSize(100);
        hc.setMinimumIdle(2);
        hc.setConnectionTimeout(10_000);          // fail after 10s instead of the 30s default
        hc.setLeakDetectionThreshold(30_000);     // log a stack trace if held > 30s
        // keep this comfortably below MySQL's wait_timeout
        hc.setMaxLifetime(25 * 60 * 1000);

        this.dataSource = new HikariDataSource(hc);
        registerLeakAlertAppender();
    }

    public static DatabaseUtils getInstance() {
        return INSTANCE;
    }

    public void setGateway(GatewayDiscordClient gateway) {
        DatabaseUtils.gateway = gateway;
    }

    /** Returns a pooled connection. Calling close() on it returns it to the pool. */
    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public void shutdown() {
        dataSource.close();
    }

    public void printException(Throwable e) {
        try {
            logger.error("Exception", e);

            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            String sStackTrace = sw.toString();

            if (sStackTrace.length() > 1000) {
                sStackTrace = sStackTrace.substring(0, 999);
            }

            sendDm("**something broke in the DB!!**\n\n ```\n" + sStackTrace+"\n```");
        } catch (Throwable e2) {
            logger.error("Exception", e2);
        }
    }

    // ---- Leak alerting -------------------------------------------------------

    private static void sendDm(String content) {
        GatewayDiscordClient gw = gateway;
        if (gw == null) {
            logger.warn("Gateway not set, cannot send DM");
            return;
        }
        gw.getUserById(Snowflake.of(OWNER_ID))
                .flatMap(user -> user.getPrivateChannel())
                .flatMap(channel -> channel.createMessage(content))
                .doOnSuccess(m -> logger.info("sent DM"))
                .doOnError(err -> logger.error("Failed to send DM", err))
                .onErrorResume(err -> Mono.empty())
                .subscribe(); // non-blocking: never block the thread that's doing the logging
    }

    private static void registerLeakAlertAppender() {
        LoggerContext ctx = (LoggerContext) LogManager.getContext(false);
        Configuration cfg = ctx.getConfiguration();

        LeakAlertAppender appender = new LeakAlertAppender();
        appender.start();
        cfg.addAppender(appender);

        // Dedicated LoggerConfig for just this logger; additivity=true keeps normal logging too
        LoggerConfig lc = new LoggerConfig(LEAK_LOGGER_NAME, Level.WARN, true);
        lc.addAppender(appender, Level.WARN, null);
        cfg.addLogger(LEAK_LOGGER_NAME, lc);
        ctx.updateLoggers();
    }

    private static class LeakAlertAppender extends AbstractAppender {

        private final AtomicLong lastAlert = new AtomicLong(0);

        LeakAlertAppender() {
            super("HikariLeakAlert", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            try {
                long now = System.currentTimeMillis();
                long last = lastAlert.get();
                if (now - last < LEAK_ALERT_COOLDOWN_MS || !lastAlert.compareAndSet(last, now)) {
                    return; // rate limit so a leak storm doesn't spam your DMs
                }

                StringBuilder msg = new StringBuilder("**DB connection leak detected!**\r\n")
                        .append(event.getMessage().getFormattedMessage()).append("\r\n");

                Throwable thrown = event.getThrown();
                if (thrown != null) {
                    StringWriter sw = new StringWriter();
                    thrown.printStackTrace(new PrintWriter(sw));
                    // drop pool-internal frames so the culprit is visible
                    String trace = Arrays.stream(sw.toString().split("\\R"))
                            .filter(l -> !l.contains("com.zaxxer.hikari"))
                            .collect(Collectors.joining("\r\n"));
                    msg.append("```\r\n").append(trace).append("\r\n```");
                }

                String out = msg.toString();
                if (out.length() > 1900) {
                    out = out.substring(0, 1890) + "\r\n```";
                }
                sendDm(out);
            } catch (Throwable t) {
                // never let alerting break logging
            }
        }
    }
}