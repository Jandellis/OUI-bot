package action.upgrades;
import action.upgrades.model.LocationEnum;
import database.DatabaseUtils;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class UpgradeImporter {

    // The embed doesn't show a sort weight for non-income upgrades (tips/work/etc.)
    private static final int OTHER_BOOST_DEFAULT = 1;

    private static final Pattern BLOCK = Pattern.compile(
            "\\*\\*(.+?)\\*\\*\\s*`\\((\\d+)/(\\d+)\\)`\\s*\\R\\s*Cost:\\s*\\$([\\d,]+)\\s*\\R\\s*Boost:\\s*([^\\r\\n]+)");
    private static final Pattern INCOME = Pattern.compile("\\+\\$([\\d,]+)/hr");
    private static final Map<String, String> CATEGORY_EMOTES;

    static {
        Map<String, String> emotes = new HashMap<>();
        emotes.put("hire", ":man_cook:");
        emotes.put("deco", ":sunflower:");
        emotes.put("ad", ":newspaper:");
        emotes.put("up", ":construction_site:");
        emotes.put("extra", ":wrench:");
        CATEGORY_EMOTES = Collections.unmodifiableMap(emotes);
    }

    static DatabaseUtils databaseUtils = DatabaseUtils.getInstance();


    public static class ParsedUpgrade {
        final String displayName;
        final int current;
        final int max;
        final long cost;
        final String boostText;

        ParsedUpgrade(String displayName, int current, int max, long cost, String boostText) {
            this.displayName = displayName;
            this.current = current;
            this.max = max;
            this.cost = cost;
            this.boostText = boostText;
        }
    }

    public static class Result {
        public int added;
        public int updated;
        public final List<String> warnings = new ArrayList<>();
    }

    public static List<ParsedUpgrade> parse(String description) {
        List<ParsedUpgrade> parsed = new ArrayList<>();
        Matcher m = BLOCK.matcher(description);
        while (m.find()) {
            parsed.add(new ParsedUpgrade(
                    m.group(1).trim(),
                    Integer.parseInt(m.group(2)),
                    Integer.parseInt(m.group(3)),
                    Long.parseLong(m.group(4).replace(",", "")),
                    m.group(5).trim()));
        }
        return parsed;
    }

    static String categoryFromTitle(LocationEnum location, String title) {
        if (location == LocationEnum.hq || location == LocationEnum.event) {
            return title.contains("Employees") ? "hire" : "extra";
        }
        if (title.contains("Decorations")) return "deco";
        if (title.contains("Advertisements")) return "ad";
        if (title.contains("Employees")) return "hire";
        if (title.contains("Upgrades")) return "up";
        return "extra"; // kiosk / truck / cart / stand / stage / suite / lodge / attractions
    }

    static String keyFromName(String displayName) {
        return displayName.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    static String labelFromBoostText(String boostText) {
        String lower = boostText.toLowerCase();
        if (lower.contains("tip")) return "more tips";
        if (lower.contains("work")) return "more work";
        return boostText.replace("$", "").trim();
    }

    public Result importUpgrades(LocationEnum locationEnum, String title, String description) throws SQLException {
        Result result = new Result();
        List<ParsedUpgrade> parsed = parse(description);
        if (parsed.isEmpty()) {
            result.warnings.add("No upgrades found in that embed.");
            return result;
        }

        String location = locationEnum.getName();
        String category = categoryFromTitle(locationEnum, title);
        boolean isExtra = category.equals("extra")
                && locationEnum != LocationEnum.hq && locationEnum != LocationEnum.event;

        try (Connection con = databaseUtils.getConnection()) {
            con.setAutoCommit(false);
            try {
                for (ParsedUpgrade p : parsed) {
                    upsert(con, result, location, category, isExtra, p);
                }
                con.commit();
            } catch (SQLException | RuntimeException e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }
        }
        return result;
    }

    private void upsert(Connection con, Result result, String location, String category,
                        boolean isExtra, ParsedUpgrade p) throws SQLException {
        if (p.current >= p.max) {
            result.warnings.add(p.displayName + ": already maxed (" + p.current + "/" + p.max
                    + "), can't derive base cost, skipped.");
            return;
        }

        long level = p.current + 1L;
        long divisor = level * level;
        if (p.cost % divisor != 0) {
            result.warnings.add(p.displayName + ": cost $" + p.cost + " isn't divisible by "
                    + divisor + " (level " + level + "), skipped.");
            return;
        }
        long baseCost = p.cost / divisor;

        Matcher income = INCOME.matcher(p.boostText);
        boolean isIncome = income.find();
        int boost = isIncome ? Integer.parseInt(income.group(1).replace(",", "")) : OTHER_BOOST_DEFAULT;
        String boostType = isIncome ? "INCOME" : "OTHER";
        String boostLabel = isIncome ? null : labelFromBoostText(p.boostText);

        Long existingBase = null;
        int existingMax = 0;
        String selectSql = "SELECT base_cost, max_level FROM upgrade_config WHERE location = ? AND display_name = ?";
        try (PreparedStatement ps = con.prepareStatement(selectSql)) {
            ps.setString(1, location);
            ps.setString(2, p.displayName);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    existingBase = rs.getLong("base_cost");
                    existingMax = rs.getInt("max_level");
                }
            }
        }

        if (existingBase != null) {
            if (existingBase != baseCost) {
                result.warnings.add(p.displayName + ": base cost changed " + existingBase + " -> " + baseCost);
            }
            if (p.max < existingMax) {
                result.warnings.add(p.displayName + ": embed max " + p.max + " is below stored max "
                        + existingMax + ", kept " + existingMax);
            }
            int newMax = Math.max(existingMax, p.max);

            String updateSql = "UPDATE upgrade_config SET base_cost = ?, max_level = ?, boost_type = ?, "
                    + "boost_label = ?, boost = IF(? = 'INCOME', ?, boost) "
                    + "WHERE location = ? AND display_name = ?";
            try (PreparedStatement ps = con.prepareStatement(updateSql)) {
                ps.setLong(1, baseCost);
                ps.setInt(2, newMax);
                ps.setString(3, boostType);
                ps.setString(4, boostLabel);
                ps.setString(5, boostType);
                ps.setInt(6, boost);
                ps.setString(7, location);
                ps.setString(8, p.displayName);
                ps.executeUpdate();
            }
            result.updated++;
        } else {
            if (!isIncome) {
                result.warnings.add(p.displayName + ": new non-income upgrade, sort weight set to "
                        + OTHER_BOOST_DEFAULT + " - adjust it manually.");
                if (boostLabel.equals("more work")) {
                    boost = 150;
                }
                if (boostLabel.equals("more tips")) {
                    boost = 120;
                }
            }
            String insertSql = "INSERT INTO upgrade_config (location, upgrade_key, display_name, category, "
                    + "emote, boost, base_cost, max_level, is_extra, boost_type, boost_label) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = con.prepareStatement(insertSql)) {
                ps.setString(1, location);
                ps.setString(2, keyFromName(p.displayName));
                ps.setString(3, p.displayName);
                ps.setString(4, category);
                ps.setString(5, CATEGORY_EMOTES.get(category));
                ps.setInt(6, boost);
                ps.setLong(7, baseCost);
                ps.setInt(8, p.max);
                ps.setBoolean(9, isExtra);
                ps.setString(10, boostType);
                ps.setString(11, boostLabel);
                ps.executeUpdate();
            }
            result.added++;
        }
    }
}