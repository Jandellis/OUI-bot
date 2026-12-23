package action.reminder.model;

public enum ContractType {
    DOUBLE_TIME_SPECIALIST("Double Time Specialist", ContractActionType.overtimeWork),
    VIP_SERVICE("VIP Service", ContractActionType.tips),
    VIP_CATERING("VIP Catering", ContractActionType.work),
    VIP_OVERTIME("VIP Overtime", ContractActionType.overtime),
    VIP("VIP", null),
    SERVICE_SPECIALIST("Service Specialist", ContractActionType.tips),
    FRONT_OF_HOUSE_SPECIALIST("Front-of-House Specialist", ContractActionType.tipsWork),
    SHIFT_SPECIALIST("Shift Specialist", ContractActionType.work),
    OVERTIME_SPECIALIST("Overtime Specialist", ContractActionType.overtime),
    SPECIALIST("Specialist", null),
    CORPORATE_RESTRUCTURING("Corporate Restructuring", ContractActionType.all),
    SERVICE_RESTRUCTURING("Service Restructuring", ContractActionType.all),
    RESTRUCTURING("Restructuring", null),
    DOUBLE_SHIFT("Double Shift", ContractActionType.overtimeWork),
    EXPRESS_CATERING("Express Catering", ContractActionType.work),
    //expect more of these to be added??
    EXPRESS("Express", null),
    POP_UP("Pop up rewards", ContractActionType.all),
    CATERING_CONTRACTS("Catering Contracts", null),
    ACTIVE_CONTRACT("Active Contract", null),
    UNKNOWN("Unknown", null);

    private final String name;
    private final ContractActionType action;

    ContractType(String name, ContractActionType action) {
        this.name = name;
        this.action = action;
    }

    public String getName() {
        return name;
    }

    public ContractActionType getAction() {
        return action;
    }

    public static ContractType fromName(String name) {
        for (ContractType type : values()) {
            if (type.name.equals(name)) {
                return type;
            }
        }
        if (name.contains(CORPORATE_RESTRUCTURING.getName())) {
            return CORPORATE_RESTRUCTURING;
        }
        if (name.contains(SERVICE_RESTRUCTURING.getName())) {
            return SERVICE_RESTRUCTURING;
        }
        return UNKNOWN;
    }
}