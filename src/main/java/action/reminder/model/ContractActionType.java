package action.reminder.model;

public enum ContractActionType {
    work,
    tips,
    overtime,
    overtimeWork,
    tipsWork,
    all;

    public String getName() {
        if (this == all) {
            return "work, tips and overtime";
        }
        if (this == overtimeWork) {
            return "work and overtime";
        }
        if (this == tipsWork) {
            return "work and tips";
        }
        return this.name();
    }
}