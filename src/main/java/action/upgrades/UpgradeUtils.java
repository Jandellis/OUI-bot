package action.upgrades;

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

}
