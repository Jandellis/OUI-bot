package action.contract;

import action.reminder.ReminderUtils;
import action.reminder.model.Contract;
import action.reminder.model.ContractActionType;
import action.reminder.model.ContractEstimate;
import action.reminder.model.Profile;
import action.reminder.model.ReminderTimes;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.Arrays;
import java.util.Collections;

import static action.contract.TestData.profile;
import static action.contract.TestData.workStats;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;

class ContractCalculatorTest {

    private final Profile profile = profile();

    private static Contract contract(int total) {
        Contract contract = new Contract("Test", null, null);
        contract.setTotal(total);
        return contract;
    }

    private static ReminderTimes tenMinuteWork() {
        ReminderTimes times = new ReminderTimes();
        times.setWork(10);
        times.setTips(5);
        times.setOvertime(30);
        return times;
    }

    @Test
    void estimatesFromStart() {
        ContractEstimate estimate = ContractCalculator.estimateFromStart(
                profile, contract(10000), tenMinuteWork(), true, false, false);

        assertEquals(100, estimate.getMin());
        assertEquals(10, estimate.getWork());
    }

    @Test
    void payoutBuffShortensEstimate() {
        Contract contract = contract(10000);
        contract.setWorkBuff(2.0);

        ContractEstimate estimate = ContractCalculator.estimateFromStart(
                profile, contract, tenMinuteWork(), true, false, false);

        assertEquals(50, estimate.getMin());
    }

    @Test
    void estimateFromStartUsesRemainingAmount() {
        Contract contract = contract(10000);
        contract.setProgress(5000);

        ContractEstimate estimate = ContractCalculator.estimateFromStart(
                profile, contract, tenMinuteWork(), true, false, false);

        assertEquals(50, estimate.getMin());
    }

    @Test
    void simulatesRemainingWorkWithNoActiveCooldowns() {
        try (MockedStatic<ReminderUtils> db = mockStatic(ReminderUtils.class)) {
            db.when(() -> ReminderUtils.loadReminder("james")).thenReturn(Collections.emptyList());

            // Works at 0, 10 and 20 minutes
            ContractEstimate estimate = ContractCalculator.estimateRemaining(
                    profile, contract(3000), tenMinuteWork(), true, false, false);

            assertEquals(20, estimate.getMin());
            assertEquals(3, estimate.getWork());
            db.verify(() -> ReminderUtils.loadReminder("james"));
        }
    }

    @Test
    void calculatesDailyMaximumIncome() {
        // 144 works + 288 tips + 48 overtimes
        assertEquals(412_800L, ContractCalculator.dailyMaxIncome(profile, contract(0), 0));
    }

    @Test
    void calculatesDailyExpressContact() {
        Contract contract = new Contract("express", "Complete 84 work shifts", " 11 Coupons");
        contract.setWorkBuff(0.81);
        contract.setWorkCoolDown(0.71);

        assertEquals(432_420L, ContractCalculator.dailyMaxIncome(profile, contract, 0));
    }

    @Test
    void usesWeeklyHistoryForActionCounts() {
        int minutes = ContractCalculator.historicalMinutes(
                Arrays.asList(workStats(0), workStats(700)), contract(0), ContractActionType.work, 50);

        assertEquals(720, minutes);
    }

    @Test
    void historyIsUnknownWithoutStats() {
        assertEquals(-1, ContractCalculator.historicalMinutes(
                Collections.emptyList(), contract(0), ContractActionType.work, 50));
    }
}
