package action.contract;

import action.reminder.ReminderUtils;
import action.reminder.model.Contract;
import action.reminder.model.Reward;
import action.reminder.model.RewardType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;

import java.util.Arrays;

import static action.contract.TestData.profile;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

class ContractFormatterTest {

    @ParameterizedTest
    @CsvSource({"45, 45m", "135, 2h 15m", "1501, 1d 1h 1m"})
    void formatsDurations(int minutes, String expected) {
        assertEquals(expected, ContractFormatter.duration(minutes));
    }

    @Test
    void showsRepPerHourOnlyBeforeStarting() {
        Contract contract = new Contract("Test", null, null);
        contract.setRep(10);
        assertEquals(" (5.0 rep/hr)", ContractFormatter.repPerHour(contract, 120));

        contract.setProgress(1);
        assertEquals("", ContractFormatter.repPerHour(contract, 120));
    }

    @Test
    void valuesLunchRushFromStoredIncome() {
        try (MockedStatic<ReminderUtils> db = mockStatic(ReminderUtils.class)) {
            db.when(() -> ReminderUtils.loadProfileIncome("james")).thenReturn(1000L);

            String text = ContractFormatter.rewardValues(
                    Arrays.asList(new Reward(1, RewardType.LUNCH_RUSH), new Reward(2, RewardType.COUPON)),
                    profile());

            assertTrue(text.contains("$18,000"));
            assertTrue(text.contains("$150,000"));
        }
    }

    @Test
    void splitsRewardsByParticipantShare() {
        Contract contract = new Contract("Test", null, null);
        contract.setRep(10);
        contract.setParticipants(Arrays.asList(new String[][]{{"111", "500", "50"}}));
        contract.setRewardList(Arrays.asList("💰 $1,000"));

        String text = ContractFormatter.participantShares(contract);

        assertTrue(text.contains("<@111> (50%)"));
        assertTrue(text.contains("$500.0"));
        assertTrue(text.contains("+5.0 Reputation"));
    }
}
