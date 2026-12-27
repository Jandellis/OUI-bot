package action.contract;

import action.reminder.model.Contract;
import action.reminder.model.ContractType;
import action.reminder.model.Profile;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Collections;

import static action.contract.TestData.profile;
import static action.contract.TestData.profileBob;
import static org.junit.jupiter.api.Assertions.assertTrue;

/*
 * Test profile:  work  $1,000 every 10 min
 *                tips    $100 every  5 min
 *                OT    $5,000 every 30 min
 */
class ContractEstimatorTest {

    private final ContractEstimator estimator = new ContractEstimator();
    private final Profile profile = profile();

    @ParameterizedTest(name = "{0}: earn ${1} in {2}")
    @CsvSource({
            "VIP_SERVICE,             10000, 8h 20m",
            "VIP_CATERING,            10000, 1h 40m",
            "VIP_OVERTIME,            10000, 1h 0m",
            "DOUBLE_TIME_SPECIALIST,  80000, 5h 0m",
            "FRONT_OF_HOUSE_SPECIALIST, 36000, 5h 0m",
            "CORPORATE_RESTRUCTURING, 86000, 5h 0m",
            "SERVICE_RESTRUCTURING,   86000, 5h 0m"
    })
    void earnMoneyContracts(ContractType type, int amount, String expected) {
        String text = estimate(type, "Earn `$" + amount + "`", amount, true);

        assertTrue(text.contains("To earn `$" + String.format("%,d", amount) + "`"), text);
        assertTrue(text.contains("without missing cooldowns **" + expected + "**"), text);
    }

    @ParameterizedTest(name = "{0}: 100 actions in {1}")
    @CsvSource({
            "SERVICE_SPECIALIST,  8h 20m",
            "SHIFT_SPECIALIST,    16h 40m",
            "EXPRESS_CATERING,    16h 40m",
            "OVERTIME_SPECIALIST, 2d 2h 0m"
    })
    void doActionContracts(ContractType type, String expected) {
        String text = estimate(type, "Complete `100` actions", 100, true);

        assertTrue(text.contains("To complete `100`"), text);
        assertTrue(text.contains("without missing cooldowns **" + expected + "**"), text);
    }

    /** 75 work (every 10 min) and 25 OT (every 30 min) both finish at 750 min. */
    @Test
//    @Disabled("Known bug: double shift ignores overtime. Enable once fixed.")
    void doubleShiftCountsWorkAndOvertime() {
        String text = estimate(ContractType.DOUBLE_SHIFT, "Complete `100` actions", 100, true);

        assertTrue(text.contains("without missing cooldowns **12h 30m**"), text);
    }

    @Test
    void expressCateringWork() {

        Contract contract = new Contract(ContractType.EXPRESS_CATERING.getName(), "Complete `100` work", "", 10, 100);
        contract.setWorkCoolDown(0.50);
        contract.setWorkBuff(0.81);
        String text = estimator.estimate(contract, profileBob(), true, Collections.emptyList());

        assertTrue(text.contains("without missing cooldowns **5h 0m**"), text);
    }

    @Test
    void nonPatreonServerAddsAMinuteToWorkCooldown() {
        String text = estimate(ContractType.SHIFT_SPECIALIST, "Complete `100` actions", 100, false);

        assertTrue(text.contains("**18h 20m**"), text);
    }

    private String estimate(ContractType type, String objective, int total, boolean patreon) {
        Contract contract = new Contract(type.getName(), objective, "", 10, total);
        return estimator.estimate(contract, profile, patreon, Collections.emptyList());
    }
}