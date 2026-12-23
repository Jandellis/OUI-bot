package action.contract;

import action.reminder.model.Contract;
import discord4j.core.object.entity.Message;
import org.junit.jupiter.api.Test;

import java.util.List;

import static action.contract.TestData.message;
import static action.contract.TestData.section;
import static action.contract.TestData.text;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ContractParserTest {

    @Test
    void parsesActiveContractProgressAndEffects() {
        Message message = message(
                text("### 📋 Shift Specialist"),
                text("**Progress:** `$2,500/$10,000`"),
                text("**Active Effects**\n**+50%** Work Payout\n**-20%** Work Cooldown"));

        Contract contract = ContractParser.parseContract(message);

        assertEquals("Shift Specialist", contract.getName());
        assertEquals(2500, contract.getProgress());
        assertEquals(10000, contract.getTotal());
        assertEquals(1.5, contract.getWorkBuff(), 0.001);
        assertEquals(0.8, contract.getWorkCoolDown(), 0.001);
    }

    @Test
    void returnsNullWithoutAHeading() {
        assertNull(ContractParser.parseContract(message(text("just some text"))));
    }

    @Test
    void parsesCateringOffer() {
        Message message = message(section(text(
                "**VIP Service**\n**Objective:** Earn `$50,000` from tips\n**Rewards:** 💰 $1,000, +10 Rep")));

        List<Contract> contracts = ContractParser.parseCateringContracts(message);

        assertEquals(1, contracts.size());
        assertEquals("VIP Service", contracts.get(0).getName());
        assertEquals(50000, contracts.get(0).getTotal());
        assertEquals(10, contracts.get(0).getRep());
    }

    @Test
    void splitsParticipantsAndUnclaimed() {
        Contract contract = new Contract("Test", null, null);
        contract.setTotal(10000);

        ContractParser.parseParticipantsAndRewards(
                message(text("**Participants**\n<@111> `$2,500` (`25%`)")), contract);

        assertEquals("25", contract.getParticipants().get(0)[2]);
        assertEquals("75", contract.getParticipants().get(1)[2]);
    }
}
