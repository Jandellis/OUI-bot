package action.contract;

import action.Action;
import action.reminder.ReminderUtils;
import action.reminder.model.Contract;
import action.reminder.model.ContractActionType;
import action.reminder.model.ContractEstimate;
import action.reminder.model.ContractMessage;
import action.reminder.model.ContractType;
import action.reminder.model.FlexStats;
import action.reminder.model.Profile;
import discord4j.common.util.Snowflake;
import discord4j.core.event.domain.message.MessageUpdateEvent;
import discord4j.core.object.entity.Message;
import discord4j.core.retriever.EntityRetrievalStrategy;
import discord4j.core.spec.EmbedCreateSpec;
import discord4j.core.spec.MessageCreateSpec;
import discord4j.core.spec.MessageEditSpec;
import discord4j.rest.util.Color;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Posts and updates estimate embeds for TacoShack contract messages.
 * _____________________________
 * Contracts are
 * _____________________________
 * Double Time Specialist - work and ot - earn $x
 * VIP Service - tips - earn $x
 * VIP Catering - work - earn $x
 * VIP Overtime - ot - earn $x
 * Service Specialist - tips - do x
 * Shift Specialist - work - do x
 * Overtime Specialist - ot - do x
 * Corporate Restructuring - work, ot, tips - earn $x
 *
 * Service Restructuring - work, ot, tips - earn $x
 * Front-of-House Specialist - tips, work - earn $x
 * Express Catering - work - do x
 * Double Shift - work, ot - do x
 *
 *
 *
 */
public class Contracts extends Action {


    private final List<String> patreonServers;
    private final ContractEstimator estimator = new ContractEstimator();

    /**
     * Loads the list of Patreon server IDs from config.
     */
    public Contracts() {
        patreonServers = Arrays.asList(config.get("patreonServers").split(","));
    }

    /**
     * Handles new TacoShack messages: replies with estimates for an active contract or a list of
     * contract offers.
     */
    @Override
    public Mono<Object> doAction(Message message) {
        if (!isFromTacoBot(message) || !message.getEmbeds().isEmpty()) {
            return Mono.empty();
        }
        try {
            // the active contract
            if (ContractParser.hasType(message, ContractType.ACTIVE_CONTRACT)) {
                handleActiveContract(message);
            }
            //list of contract offers
            if (ContractParser.hasType(message, ContractType.CATERING_CONTRACTS)) {
                handleContractOffers(message);
            }
        } catch (Exception e) {
            printException(e);
        }
        return Mono.empty();
    }

    /**
     * Handles edited TacoShack messages: when one shows a single contract offer, posts or updates
     * its detailed estimate and saves the contract.
     */
    protected Mono<Object> doUpdateEvent(MessageUpdateEvent event) {
        Message message = event.getMessage().block();
        if (!isFromTacoBot(message)) {
            return Mono.empty();
        }
        try {
            Profile profile = loadProfile(message);
            if (profile == null) {
                return Mono.empty();
            }
            Message fresh = message.getClient()
                    .withRetrievalStrategy(EntityRetrievalStrategy.REST)
                    .getMessageById(message.getChannelId(), message.getId())
                    .block();
            if (!isContractOffer(fresh)) {
                return Mono.empty();
            }
            Contract contract = ContractParser.parseContract(fresh);
            if (contract == null) {
                return Mono.empty();
            }
            if (contract.getName().equals("Catering Contracts")) {
                logger.info("Catering Contracts has been updated, it should not get here");
                return doAction(fresh);
            }
            logger.info(contract.toString());

            upsertEmbed(message, profile, buildOfferEmbed(contract, profile, fresh));
            ReminderUtils.insertContract(contract, true);
        } catch (Exception e) {
            printException(e);
        }
        return Mono.empty();
    }

    // ---- Handlers ----

    /**
     * Replies with the time left on an active contract and each participant's rewards.
     */
    private void handleActiveContract(Message message) {
        Profile profile = loadProfile(message);
        Contract contract = ContractParser.parseContract(message);
        if (profile == null || contract == null) {
            return;
        }
        ContractParser.parseParticipantsAndRewards(message, contract);
        logger.info("Active - {}", contract);

        EmbedCreateSpec.Builder embed = newEmbed("Contract Estimates");
        addActiveEstimates(embed, contract, profile, message);

        String rewards = ContractFormatter.participantShares(contract);
        if (!rewards.isEmpty()) {
            embed.addField("Rewards", rewards, false);
        }
        postEmbed(message, profile, embed.build());
    }

    /**
     * Replies with an estimate for each offered contract and saves the offers.
     */
    private void handleContractOffers(Message message) {
        Profile profile = loadProfile(message);
        if (profile == null) {
            return;
        }
        List<FlexStats> stats = loadStats(profile);
        EmbedCreateSpec.Builder embed = newEmbed("Contract Estimates");

        for (Contract contract : ContractParser.parseCateringContracts(message)) {
            logger.info("Catering Contract - {}", contract);
            String estimate = estimator.estimate(contract, profile, isPatreonServer(message), stats);
            if (!estimate.isEmpty()) {
                embed.addField("⭐ " + contract.getName(), estimate, false);
            }
            ReminderUtils.insertContract(contract, false);
        }
        upsertEmbed(message, profile, embed.build());
    }

    // ---- Embed content ----
    /**
     * Adds the time-remaining field, based on money left or actions left depending on the type.
     */
    private void addActiveEstimates(EmbedCreateSpec.Builder embed, Contract contract,
                                    Profile profile, Message message) {
        ActionFlags flags = ActionFlags.of(contract);
        String fieldName = "⭐ " + contract.getName();

        boolean byEarnings = contract.isContractType(ContractType.RESTRUCTURING)
                || contract.isContractType(ContractType.VIP)
                || contract.isContractType(ContractType.DOUBLE_TIME_SPECIALIST)
                || contract.isContractType(ContractType.FRONT_OF_HOUSE_SPECIALIST);

        if (byEarnings) {
            if (hasIncomeFor(profile, flags)) {
                embed.addField(fieldName, remainingEarningsText(contract, profile, flags), false);
            }
            return;
        }

        List<FlexStats> stats = loadStats(profile);
        boolean patreon = isPatreonServer(message);
        List<String> estimates = new ArrayList<>();

        if (contract.isContractType(ContractType.DOUBLE_SHIFT)) {
            estimates.add(estimator.completeXText(contract, profile, patreon,
                    profile.getStatus().getWork(), ContractActionType.overtimeWork, true, stats));
        } else {
            if (flags.work()) {
                estimates.add(estimator.completeXText(contract, profile, patreon,
                        profile.getStatus().getWork(), ContractActionType.work, true, stats));
            }
            if (flags.tips()) {
                estimates.add(estimator.completeXText(contract, profile, patreon,
                        profile.getStatus().getTips(), ContractActionType.tips, true, stats));
            }
            if (flags.overtime()) {
                estimates.add(estimator.completeXText(contract, profile, patreon,
                        profile.getStatus().getOt(), ContractActionType.overtime, true, stats));
            }
        }

        if (!estimates.isEmpty()) {
            embed.addField(fieldName, String.join("\n\n", estimates), false);
        }
    }

    /** True if the contract uses at least one action, and we know the income for each one it uses. */
    private boolean hasIncomeFor(Profile profile, ActionFlags flags) {
        return (flags.work() || flags.tips() || flags.overtime())
                && (!flags.work() || profile.getWorkIncome() > 0)
                && (!flags.tips() || profile.getTipsIncome() > 0)
                && (!flags.overtime() || profile.getOvertimeIncome() > 0);
    }

    /**
     * Builds the "It will take..." text for an active "earn $X" contract.
     */
    private String remainingEarningsText(Contract contract, Profile profile, ActionFlags flags) {
        ContractEstimate estimate = ContractCalculator.estimateRemaining(profile, contract,
                ContractCalculator.reminderTimes(profile), flags.work(), flags.overtime(), flags.tips());
        String time = ContractFormatter.duration(estimate.getMin() / contract.participantCount());
        String people = contract.participantCount() > 1
                ? " for " + contract.participantCount() + " people "
                : " you ";
        return "It will take" + people + time + " to earn $"
                + String.format("%,d", contract.getTotal() - contract.getProgress())
                + ContractFormatter.actionCounts(contract.getActionType(), estimate);
    }

    /**
     * Builds the detailed embed for one offer: length, income boost and reward values.
     */
    private EmbedCreateSpec buildOfferEmbed(Contract contract, Profile profile, Message message) {
        List<FlexStats> stats = loadStats(profile);
        long hourIncome = contract.getHourIncomeBuff() > 0
                ? ReminderUtils.loadProfileIncome(profile.getName())
                : 0;
        Contract unbuffed = new Contract(null, null, null);

        long historical = ContractCalculator.dailyHistoricalIncome(profile, contract, stats, hourIncome);
        long historicalGain = historical
                - ContractCalculator.dailyHistoricalIncome(profile, unbuffed, stats, hourIncome);
        long max = ContractCalculator.dailyMaxIncome(profile, contract, hourIncome);
        long maxGain = max - ContractCalculator.dailyMaxIncome(profile, unbuffed, hourIncome);

        EmbedCreateSpec.Builder embed = newEmbed(contract.getName() + " Estimates");
        String length = estimator.estimate(contract, profile, isPatreonServer(message), stats);
        if (!length.isEmpty()) {
            embed.addField("Length", length, false);
        }
        embed.addField("Boost", ContractFormatter.boost(
                historicalGain, percentOf(historicalGain, historical),
                maxGain, percentOf(maxGain, max)), false);
        embed.addField("Rewards",
                ContractFormatter.rewardValues(ContractParser.parseRewards(contract), profile), false);
        return embed.build();
    }

    // ---- Discord and lookup helpers ----


    /**
     * True if the message looks like a single contract offer.
     */
    private boolean isContractOffer(Message message) {
        return ContractParser.hasType(message, ContractType.RESTRUCTURING)
                || ContractParser.hasType(message, ContractType.VIP)
                || ContractParser.hasType(message, ContractType.SPECIALIST)
                || ContractParser.hasType(message, ContractType.DOUBLE_SHIFT)
                || ContractParser.hasType(message, ContractType.EXPRESS);
    }

    /**
     * True if the message is in one of the configured Patreon servers.
     */
    private boolean isPatreonServer(Message message) {
        return message.getGuildId()
                .map(guild -> patreonServers.contains(guild.asString()))
                .orElse(false);
    }

    /**
     * Loads the profile of the user the message belongs to, or null if there isn't one.
     */
    private Profile loadProfile(Message message) {
        String userName = getContainerUser(message);
        return userName == null ? null : ReminderUtils.loadProfileByUserName(userName);
    }

    /**
     * Loads the player's activity stats for the last week.
     */
    private List<FlexStats> loadStats(Profile profile) {
        return ReminderUtils.loadFlexStats(0, 7, Collections.singletonList(profile.getName()));
    }

    /**
     * Starts an embed with the standard colour and the given title.
     */
    private EmbedCreateSpec.Builder newEmbed(String title) {
        EmbedCreateSpec.Builder embed = EmbedCreateSpec.builder();
        embed.color(Color.SUMMER_SKY);
        embed.title(title);
        return embed;
    }

    /** Edits our earlier reply to this message if there is one, otherwise posts a new one. */
    private void upsertEmbed(Message source, Profile profile, EmbedCreateSpec embed) {
        ContractMessage existing = ReminderUtils.loadContractMessage(source.getId().asString());
        if (existing == null) {
            postEmbed(source, profile, embed);
            return;
        }
        source.getChannel()
                .flatMap(channel -> channel.getMessageById(Snowflake.of(existing.getCylonId())))
                .flatMap(reply -> reply.edit(MessageEditSpec.builder().addEmbed(embed).build()))
                .block();
    }

    /**
     * Posts a new reply, records it against the source message and adds the reaction.
     */
    private void postEmbed(Message source, Profile profile, EmbedCreateSpec embed) {
        Message reply = source.getChannel()
                .flatMap(channel -> channel.createMessage(
                        MessageCreateSpec.builder().addEmbed(embed).build()))
                .block();
        ReminderUtils.createContractMessage(source.getId().asString(), reply.getId().asString());
        react(source, profile);
    }

    /**
     * {@code part} as a percentage of {@code whole}, or 0 if whole is 0.
     */
    private static double percentOf(long part, long whole) {
        return whole == 0 ? 0 : (double) part / whole * 100;
    }

    /** Which actions count towards an active contract. */
    private static final class ActionFlags {

        private final boolean work;
        private final boolean overtime;
        private final boolean tips;

        /**
         * Stores which actions apply.
         */
        private ActionFlags(boolean work, boolean overtime, boolean tips) {
            this.work = work;
            this.overtime = overtime;
            this.tips = tips;
        }

        /**
         * True if work counts.
         */
        boolean work() {
            return work;
        }

        /**
         * True if overtime counts.
         */
        boolean overtime() {
            return overtime;
        }

        /**
         * True if tips count.
         */
        boolean tips() {
            return tips;
        }

        /**
         * Works out the flags from the contract type, with the objective text as a fallback.
         */
        static ActionFlags of(Contract contract) {
            boolean everything = isAny(contract,
                    ContractType.CORPORATE_RESTRUCTURING, ContractType.SERVICE_RESTRUCTURING);
            boolean doubles = isAny(contract,
                    ContractType.DOUBLE_TIME_SPECIALIST, ContractType.DOUBLE_SHIFT);
            boolean frontOfHouse = isAny(contract, ContractType.FRONT_OF_HOUSE_SPECIALIST);
            String objective = contract.getObjective();

            boolean work = everything || doubles || frontOfHouse
                    || isAny(contract, ContractType.SHIFT_SPECIALIST, ContractType.VIP_CATERING,
                    ContractType.EXPRESS_CATERING)
                    || objective.contains("from work");
            boolean overtime = everything || doubles
                    || isAny(contract, ContractType.OVERTIME_SPECIALIST, ContractType.VIP_OVERTIME)
                    || objective.contains("from overtime");
            boolean tips = everything || frontOfHouse
                    || isAny(contract, ContractType.SERVICE_SPECIALIST, ContractType.VIP_SERVICE)
                    || objective.contains("from tips");
            // "from work and overtime" doesn't contain "from overtime"
            overtime |= objective.contains("from work and overtime");
            return new ActionFlags(work, overtime, tips);
        }

        /**
         * True if the contract is any of the given types.
         */
        private static boolean isAny(Contract contract, ContractType... types) {
            return Arrays.stream(types).anyMatch(contract::isContractType);
        }
    }
}