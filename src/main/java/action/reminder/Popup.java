package action.reminder;

import action.Action;
import action.reminder.model.Contract;
import action.reminder.model.FlexStats;
import action.reminder.model.Profile;
import action.reminder.model.Reward;
import discord4j.core.object.entity.Message;
import discord4j.core.spec.EmbedCreateSpec;
import discord4j.core.spec.MessageCreateSpec;
import discord4j.rest.util.Color;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Popup  extends Action {

    String tacoBot = "490707751832649738";

    public Popup() {
        param = "cypop";
    }


    @Override
    public Mono<Object> doAction(Message message) {
        try {

            String action = getAction(message);

            if (action != null) {

                List<Contract> contracts = new ArrayList<>();
                String userId = message.getAuthor().get().getId().asString();
                Profile profile = ReminderUtils.loadProfileById(userId);

                /**
                 *
                 ✅ >0% — 🧾 50 Coupons • ⚡ −5% Tips Cooldown, −5% OT Cooldown (30d)
                 ✅ 10% — 🎟 5 Golden Tickets • ⚡ −10% Tips Cooldown, −10% OT Cooldown (30d)
                 ✅ 25% — ⏰ 8 Lunch Rushes • ⚡ −15% Tips Cooldown, −15% OT Cooldown (30d)
                 ✅ 40% — 🎟 10 Golden Tickets • ⚡ −20% Tips Cooldown, −20% OT Cooldown (30d)
                 ✅ 55% — 🧾 100 Coupons • ⚡ −25% Tips Cooldown, −25% OT Cooldown (30d)
                 ✅ 70% — 🎟 15 Golden Tickets • ⚡ −30% Tips Cooldown, −30% OT Cooldown (30d)
                 ✅ 85% — ⏰ 23 Lunch Rushes • ⚡ −40% Tips Cooldown, −40% OT Cooldown, +10% Tips Payout (30d)
                 🔒 100% — 🎟 38 Golden Tickets • ⚡ −50% Tips Cooldown, −50% OT Cooldown, +25% Tips Payout (30d)
//                 */
//                Contract zero = new Contract(">0%", "", "\uD83E\uDDFE 50 Coupons");
//                zero.setTipsCoolDown(0.95);
//                zero.setOvertimeCoolDown(0.95);
//                contracts.add(zero);
//
//                Contract ten = new Contract("10%", "", "\uD83C\uDF9F 5 Golden Tickets, \uD83E\uDDFE 50 Coupons");
//                ten.setTipsCoolDown(0.90);
//                ten.setOvertimeCoolDown(0.90);
//                contracts.add(ten);
//
//                Contract tewetyFive = new Contract("25%", "", "\u23F0 8 Lunch Rushes, \uD83C\uDF9F 5 Golden Tickets, \uD83E\uDDFE 50 Coupons");
//                tewetyFive.setTipsCoolDown(0.85);
//                tewetyFive.setOvertimeCoolDown(0.85);
//                contracts.add(tewetyFive);
//
//                Contract forty = new Contract("40%", "", "\uD83C\uDF9F 15 Golden Tickets, \u23F0 8 Lunch Rushes, \uD83E\uDDFE 50 Coupons");
//                forty.setTipsCoolDown(0.80);
//                forty.setOvertimeCoolDown(0.80);
//                contracts.add(forty);
//
//                Contract fiftyFive = new Contract("55%", "", "\uD83E\uDDFE 150 Coupons, \uD83C\uDF9F 15 Golden Tickets, \u23F0 8 Lunch Rushes");
//                fiftyFive.setTipsCoolDown(0.75);
//                fiftyFive.setOvertimeCoolDown(0.75);
//                contracts.add(fiftyFive);
//
//                Contract seventy = new Contract("70%", "", "\uD83C\uDF9F 30 Golden Tickets, \uD83E\uDDFE 150 Coupons, \u23F0 8 Lunch Rushes");
//                seventy.setTipsCoolDown(0.70);
//                seventy.setOvertimeCoolDown(0.70);
//                contracts.add(seventy);
//
//                Contract eightyFive = new Contract("85%", "", "\u23F0 31 Lunch Rushes, \uD83C\uDF9F 30 Golden Tickets, \uD83E\uDDFE 150 Coupons");
//                eightyFive.setTipsCoolDown(0.60);
//                eightyFive.setOvertimeCoolDown(0.60);
//                eightyFive.setTipsBuff(1.10);
//                contracts.add(eightyFive);
//
//                Contract oneHundard = new Contract("100%", "", "\uD83C\uDF9F 68 Golden Tickets, \u23F0 31 Lunch Rushes, \uD83E\uDDFE 150 Coupons");
//                oneHundard.setTipsCoolDown(0.50);
//                oneHundard.setOvertimeCoolDown(0.50);
//                oneHundard.setTipsBuff(1.25);
//                contracts.add(oneHundard);

/*
✅ >0% — 🧾 50 Coupons • ⚡ +5% Hourly Income, +5% OT Payout (30d)
🔒 10% — 🎟 5 Golden Tickets • ⚡ +10% Hourly Income, +10% OT Payout (30d)
🔒 25% — ⏰ 8 Lunch Rushes • ⚡ +15% Hourly Income, +15% OT Payout (30d)
🔒 40% — 🎟 10 Golden Tickets • ⚡ +20% Hourly Income, +20% OT Payout (30d)
🔒 55% — 🧾 100 Coupons • ⚡ +25% Hourly Income, +25% OT Payout (30d)
🔒 70% — 🎟 15 Golden Tickets • ⚡ +30% Hourly Income, +30% OT Payout (30d)
🔒 85% — ⏰ 23 Lunch Rushes • ⚡ +40% Hourly Income, +40% OT Payout, +10% Work Payout (30d)
🔒 100% — 🎟 38 Golden Tickets • ⚡ +50% Hourly Income, +50% OT Payout, +25% Work Payout (30d)
 */
                Contract zero = new Contract(">0%", "", "\uD83E\uDDFE 50 Coupons");
                zero.setHourIncomeBuff(1.05);
                zero.setOvertimeBuff(1.05);
                contracts.add(zero);

                Contract ten = new Contract("10%", "", "\uD83C\uDF9F 5 Golden Tickets, \uD83E\uDDFE 50 Coupons");
                ten.setHourIncomeBuff(1.1);
                ten.setOvertimeBuff(1.1);
                contracts.add(ten);

                Contract tewetyFive = new Contract("25%", "", "\u23F0 8 Lunch Rushes, \uD83C\uDF9F 5 Golden Tickets, \uD83E\uDDFE 50 Coupons");

                tewetyFive.setHourIncomeBuff(1.15);
                tewetyFive.setOvertimeBuff(1.15);
                contracts.add(tewetyFive);

                Contract forty = new Contract("40%", "", "\uD83C\uDF9F 15 Golden Tickets, \u23F0 8 Lunch Rushes, \uD83E\uDDFE 50 Coupons");

                forty.setHourIncomeBuff(1.2);
                forty.setOvertimeBuff(1.2);
                contracts.add(forty);

                Contract fiftyFive = new Contract("55%", "", "\uD83E\uDDFE 150 Coupons, \uD83C\uDF9F 15 Golden Tickets, \u23F0 8 Lunch Rushes");

                fiftyFive.setHourIncomeBuff(1.25);
                fiftyFive.setOvertimeBuff(1.25);
                contracts.add(fiftyFive);

                Contract seventy = new Contract("70%", "", "\uD83C\uDF9F 30 Golden Tickets, \uD83E\uDDFE 150 Coupons, \u23F0 8 Lunch Rushes");

                seventy.setHourIncomeBuff(1.3);
                seventy.setOvertimeBuff(1.3);
                contracts.add(seventy);

                Contract eightyFive = new Contract("85%", "", "\u23F0 31 Lunch Rushes, \uD83C\uDF9F 30 Golden Tickets, \uD83E\uDDFE 150 Coupons");

                eightyFive.setHourIncomeBuff(1.4);
                eightyFive.setOvertimeBuff(1.4);
                eightyFive.setWorkBuff(1.1);

                contracts.add(eightyFive);

                Contract oneHundard = new Contract("100%", "", "\uD83C\uDF9F 68 Golden Tickets, \u23F0 31 Lunch Rushes, \uD83E\uDDFE 150 Coupons");
                oneHundard.setHourIncomeBuff(1.50);
                oneHundard.setOvertimeBuff(1.5);
                oneHundard.setWorkBuff(1.25);
                contracts.add(oneHundard);

                Contracts contractsObj = new Contracts();

                List<String> id = new ArrayList<>();
                id.add(profile.getName());
                List<FlexStats> flexStats = ReminderUtils.loadFlexStats(0,7 , id);

                long hourIncome = 0;


                EmbedCreateSpec.Builder embed = EmbedCreateSpec.builder();
                embed.color(Color.SUMMER_SKY);
                embed.title("Milestone Rewards");

                for (Contract contract : contracts) {
                    int length = 30;
                    long flex = contractsObj.getFlexValues(profile, contract, message, flexStats, hourIncome) *length;
                    long flexBaseline = contractsObj.getBaselineFlexValues(profile, message, flexStats, hourIncome) *length;
                    long defaultValue = contractsObj.getDefaultValues(profile, contract, message, hourIncome) *length;
                    long defaultBaseline = contractsObj.getBaselineDefaultValues(profile, message, hourIncome) *length;



                    logger.info("flex={}, flexBaseline={}, defaultValue={}, defaultBaseline={}",
                            flex, flexBaseline, defaultValue, defaultBaseline);

                    double flexPct = flex == 0 ? 0 : (double)(flex - flexBaseline) / flex * 100;
                    double defaultPct = defaultValue == 0 ? 0 : (double)(defaultValue - defaultBaseline) / defaultValue * 100;

                    String increaseMessage = String.format(
                            " - Grind based on your history `$" + String.format("%,d", flex - flexBaseline) +"` or **%.1f%%** " + contractsObj.getEmote(flexPct)+"\n"+
                                    " - Grind without missing any cooldowns  `$" + String.format("%,d", defaultValue - defaultBaseline) +"` or **%.1f%%** "+contractsObj.getEmote(defaultPct) + "\n",
                            flexPct, defaultPct
                    );

                    List<Reward> rewardList = contractsObj.parseRewards(contract);
                    StringBuilder rewards = new StringBuilder();
                    for (Reward reward : rewardList) {
                        rewards.append(" - ");
                        rewards.append(reward.getType().getType());
                        long total = 0;
                        String aprox = " approx: ";
                        switch (reward.getType()) {
                            case CASH:
                                total = reward.getAmount();
                                aprox = "";
                                break;
                            case COUPON:
                                total = reward.getAmount() * 75000;
                                break;
                            case LUNCH_RUSH:
                                total = reward.getAmount() * ReminderUtils.loadProfileIncome(profile.getName()) * 18;
                                break;
                            case GOLDEN_TICKET:
                                total = reward.getAmount() * 1250000;
                                break;
                        }
                        rewards.append(aprox);
                        rewards.append("$").append(String.format("%,d", total)).append("\n");

                    }
                    embed.addField(contract.getName(), increaseMessage + rewards.toString(), false);

                }

                Message cylonMsg = message.getChannel().flatMap(channel -> {
                    return channel.createMessage(MessageCreateSpec.builder()
                            .addEmbed(embed.build())
                            .build());
                }).block();
                return Mono.empty();
            }


        } catch (Exception e) {
            printException(e);
        }


        return Mono.empty();
    }
}
