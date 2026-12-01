package action.upgrades.model;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

public class Location {

    LocationEnum name;
    private volatile HashMap<String, Upgrade> upgrades;

    public Location(LocationEnum name) {
        this.name = name;
        this.upgrades = new HashMap<>();
    }

//    public void addUpgrade(String name, String fullName, int boost, int cost, int max) {
//        upgrades.put(name, new Upgrade(name, fullName, boost, cost, max));
//    }
    public void addUpgrade(String name, String fullName, int boost, int cost, int max, String emote) {
        Upgrade upgrade = new Upgrade(name, fullName, boost, cost, max, emote);
        upgrades.put(name, upgrade);
    }
    public void addUpgrade(String name, String fullName, int boost, int cost, int max, String emote, boolean optional) {
        Upgrade upgrade = new Upgrade(name, fullName, boost, cost, max, emote);
        upgrade.setOptional(optional);
        upgrades.put(name, upgrade);
    }
    // method used by the db
    public void addUpgrade(String name, String fullName, int boost, int cost, int max,
                           String emote, boolean optional, boolean income, String boostLabel) {
        Upgrade upgrade = new Upgrade(name, fullName, boost, cost, max, emote);
        upgrade.setOptional(optional);
        upgrade.setIncome(income);
        upgrade.setBoostLabel(boostLabel);
        upgrades.put(name, upgrade);
    }

    public void replaceUpgrades(Map<String, Upgrade> fresh) {
        this.upgrades = new HashMap<>(fresh);
    }

    public int getCost(String name, int position) {
        if (!upgrades.containsKey(name)) {
            return -2;
        }
        Upgrade upgrade = upgrades.get(name);
        if ( upgrade.max < position) {
            return -1;
        }

        return upgrade.cost * position * position;
    }

    public LocationEnum getName() {
        return name;
    }

    public HashMap<String, Upgrade> getUpgrades() {
        return upgrades;
    }

    public Upgrade getUpgrade(String line){
        AtomicReference<Upgrade> upgradeItem = new AtomicReference<>();

        upgrades.forEach((name, upgrade) -> {
            if (line.contains("**"+upgrade.fullName+"**")) {
                upgradeItem.set(upgrade);
                //**Booth** `(13/35)`
                try {
                    String position = line.split("`")[1].split("/")[0];
                    if (this.name != LocationEnum.event) {
                        position = position.substring(1);
                    }
                    upgradeItem.get().setPosition(Integer.parseInt(position));
                } catch (ArrayIndexOutOfBoundsException e) {
                    upgradeItem.get().setPosition(1);

                }

            }
        });
        return upgradeItem.get();
    }


    public Upgrade getUpgradeDesc(String desc){
        AtomicReference<Upgrade> upgradeItem = new AtomicReference<>();

        upgrades.forEach((name, upgrade) -> {
            if (desc.contains(upgrade.fullName)) {
                upgradeItem.set(upgrade);
                upgradeItem.get().setPosition(1);

            }
        });
        return upgradeItem.get();
    }


}
