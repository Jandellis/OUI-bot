package action.upgrades;

import action.upgrades.model.Location;
import action.upgrades.model.LocationEnum;
import action.upgrades.model.UserUpgrades;
import bot.Config;
import database.DatabaseUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class UpgradeUtils {

    protected static final Logger logger = LogManager.getLogger("ouiBot");

    static DatabaseUtils databaseUtils = DatabaseUtils.getInstance();


    public static List<UserUpgrades> loadUserUpgrades (String name, String location) {

        List<UserUpgrades> upgrades = new ArrayList<>();
        try {
            Connection con = databaseUtils.getConnection();
            Statement st = con.createStatement();

            LocalDateTime oneWeek = LocalDateTime.now().minusDays(7).minusHours(12);

            PreparedStatement pst = con.prepareStatement("SELECT name, location, upgrade, progress FROM user_upgrades WHERE name = ? and location = ?");
            pst.setString(1, name);
            pst.setString(2, location);
            ResultSet rs = pst.executeQuery();
            while (rs.next()) {

                UserUpgrades userUpgrades = new UserUpgrades(rs.getString(1),
                        rs.getString(2),
                        rs.getString(3),
                        rs.getInt(4)
                        );
                upgrades.add(userUpgrades);
            }


            st.executeBatch();
            con.close();
        } catch (SQLException ex) {
            databaseUtils.printException(ex);
        }
        return upgrades;
    }


    public static UserUpgrades loadUserUpgrade (String name, String location, String item ) {

        List<UserUpgrades> upgrades = new ArrayList<>();
        try {
            Connection con = databaseUtils.getConnection();
//            Statement st = con.createStatement();

            LocalDateTime oneWeek = LocalDateTime.now().minusDays(7).minusHours(12);

            PreparedStatement pst = con.prepareStatement("SELECT name, location, upgrade, progress FROM user_upgrades " +
                    "WHERE name = ? and location = ? and upgrade = ?");
            pst.setString(1, name);
            pst.setString(2, location);
            pst.setString(3, item);
            ResultSet rs = pst.executeQuery();
            while (rs.next()) {

                UserUpgrades userUpgrades = new UserUpgrades(rs.getString(1),
                        rs.getString(2),
                        rs.getString(3),
                        rs.getInt(4)
                );
                con.close();
                return userUpgrades;
            }


//            st.executeBatch();
            con.close();
        } catch (SQLException ex) {
            databaseUtils.printException(ex);
        }
        return null;
    }


    public static void addUserUpgrades(UserUpgrades userUpgrades) {
        try {
            Connection con = databaseUtils.getConnection();
            Statement st = con.createStatement();

            PreparedStatement pst = con.prepareStatement("SELECT id, name, location, upgrade, progress FROM user_upgrades WHERE name = ? and location = ? and upgrade = ?");
            pst.setString(1, userUpgrades.getName());
            pst.setString(2, userUpgrades.getLocation());
            pst.setString(3, userUpgrades.getUpgrade());
            ResultSet rs = pst.executeQuery();
            int id = -1;
            while (rs.next()) {
                id = rs.getInt(1);
            }

            if (id == -1) {
                String sql = "insert into user_upgrades (name, location, upgrade, progress) " +
                        "VALUES (?, ?, ?, ?)";
                PreparedStatement p = con.prepareStatement(sql);
                p.setString(1, userUpgrades.getName());
                p.setString(2, userUpgrades.getLocation());
                p.setString(3, userUpgrades.getUpgrade());
                p.setInt(4, userUpgrades.getProgress());
                p.execute();
            } else {
                String sql = "update user_upgrades set progress = ? " +
                        "WHERE name = ? and location = ?  and upgrade = ?";
                PreparedStatement p = con.prepareStatement(sql);
                p.setString(2, userUpgrades.getName());
                p.setString(3, userUpgrades.getLocation());
                p.setString(4, userUpgrades.getUpgrade());
                p.setInt(1, userUpgrades.getProgress());
                p.execute();
            }
            st.executeBatch();
            con.close();
        } catch (SQLException ex) {
            databaseUtils.printException(ex);
        }
    }

    public static boolean loadLocationFromDb(Location target) {
        String sql = "SELECT upgrade_key, display_name, emote, boost, base_cost, max_level, "
                + "is_extra, boost_type, boost_label "
                + "FROM upgrade_config WHERE location = ?";

        Location staging = new Location(target.getName());

        try (Connection con = databaseUtils.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, target.getName().getName());

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    staging.addUpgrade(
                            rs.getString("upgrade_key"),
                            rs.getString("display_name"),
                            rs.getInt("boost"),
                            Math.toIntExact(rs.getLong("base_cost")),
                            rs.getInt("max_level"),
                            rs.getString("emote"),
                            rs.getBoolean("is_extra"),
                            "INCOME".equals(rs.getString("boost_type")),
                            rs.getString("boost_label"));
                }
            }
        } catch (SQLException | ArithmeticException e) {
            // ArithmeticException = a base_cost too big for the int-based Upgrade
            databaseUtils.printException(e);
            return false;
        }

        if (staging.getUpgrades().isEmpty()) {
            logger.warn("No upgrades in DB for " + target.getName().getName() + ", keeping existing");
            return false;
        }

        target.replaceUpgrades(staging.getUpgrades());
        logger.info("Loaded " + staging.getUpgrades().size() + " upgrades for " + target.getName().getName());
        return true;
    }

    /**
     * Deletes all user progress and upgrade definitions for a location.
     * @return {userRowsDeleted, configRowsDeleted}
     */
    public static int[] resetLocation(LocationEnum locationEnum) throws SQLException {
        String location = locationEnum.getName();
        int userRows = 0;
        int configRows = 0;

        try (Connection con = databaseUtils.getConnection()) {
            con.setAutoCommit(false);
            try (PreparedStatement users = con.prepareStatement("DELETE FROM user_upgrades WHERE location = ?");
                 PreparedStatement config = con.prepareStatement("DELETE FROM upgrade_config WHERE location = ?")) {

                users.setString(1, location);
                userRows = users.executeUpdate();

                config.setString(1, location);
                configRows = config.executeUpdate();

                con.commit();
            } catch (SQLException | RuntimeException e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }
        }
        return new int[]{userRows, configRows};
    }



}
