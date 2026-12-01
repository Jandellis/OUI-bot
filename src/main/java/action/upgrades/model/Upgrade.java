package action.upgrades.model;

public class Upgrade {
    String name;
    String fullName;
    int cost;
    int boost;
    int max;
    Integer position;
    boolean optional = false;
    boolean hire = false;
    String emote;
    private boolean income = true;
    private String boostLabel;

    public Upgrade(String name, String fullName, int boost, int cost, int max, String emote) {
        this.name = name;
        this.fullName = fullName;
        this.cost = cost;
        this.boost = boost;
        this.max = max;
        this.position = null;
        this.emote = emote;
    }

    public String getName() {
        return name;
    }

    public int getCost() {
        return cost;
    }

    public int getMax() {
        return max;
    }

    public Integer getPosition() {
        return position;
    }

    public void setPosition(Integer position) {
        this.position = position;
    }

    public boolean isOptional() {
        return optional;
    }

    public void setOptional(boolean optional) {
        this.optional = optional;
    }

    public int getBoost() {
        return boost;
    }

    public boolean isHire() {
        return hire;
    }

    public void setHire(boolean hire) {
        this.hire = hire;
    }

    public String getEmote() {
        return emote;
    }
    public boolean isIncome() { return income; }
    public void setIncome(boolean income) { this.income = income; }

    public String getBoostLabel() { return boostLabel; }
    public void setBoostLabel(String boostLabel) { this.boostLabel = boostLabel; }
}
