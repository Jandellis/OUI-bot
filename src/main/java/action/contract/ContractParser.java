package action.contract;

import action.reminder.model.Contract;
import action.reminder.model.ContractType;
import action.reminder.model.Reward;
import action.reminder.model.RewardType;
import discord4j.core.object.entity.Message;
import discord4j.discordjson.json.ComponentData;
import discord4j.discordjson.possible.Possible;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Reads TacoShack contract data out of Discord message components. */
final class ContractParser {

    private static final Logger logger = LoggerFactory.getLogger(ContractParser.class);

    private static final int SECTION = 9;
    private static final int TEXT_DISPLAY = 10;

    // "**+50%** Work Payout"  ->  "+50", "Work Payout"
    private static final Pattern EFFECT = Pattern.compile("\\*\\*([+-]\\d+)%\\*\\*\\s+(.*)");

    // "**Progress:** `$2,500/$10,000`" or "**Progress:** `40/100`"  ->  "2,500", "10,000"
    private static final Pattern PROGRESS = Pattern.compile("\\*\\*Progress:\\*\\*\\s*[^`]*`\\$?([\\d,]+)/\\$?([\\d,]+)`");

    // "**Objective:** Earn `$50,000` from tips"  ->  "50,000"
    private static final Pattern OBJECTIVE_TOTAL = Pattern.compile("\\*\\*Objective:\\*\\*.*`\\$?([\\d,]+)`");

    // "### 📋 Shift Specialist"  ->  "Shift Specialist"
    private static final Pattern HEADING_NAME = Pattern.compile("^#{1,3}\\s+\\S+\\s+(.+)$");

    // "**VIP Service**"  ->  "VIP Service"
    private static final Pattern BOLD_NAME = Pattern.compile("\\*\\*(.+?)\\*\\*");

    // "**Objective:** Complete `100` work shifts"  ->  "Complete `100` work shifts"
    private static final Pattern OBJECTIVE = Pattern.compile("\\*\\*Objective:\\*\\*\\s*(.+)");

    // "**Rewards:** 💰 $1,000, +10 Rep"  ->  "💰 $1,000, +10 Rep"
    private static final Pattern REWARDS = Pattern.compile("\\*\\*Rewards:\\*\\*\\s*(.+)");

    // "+10 Rep" or "+10 Reputation"  ->  "10"
    private static final Pattern REP = Pattern.compile("\\+(\\d+)\\s+Rep(?:utation)?");

    // "**Reputation:** +10 Reputation" or "**Reputation:** 10 Reputation"  ->  "10"
    private static final Pattern REPUTATION = Pattern.compile("\\+?(\\d+)\\s+Reputation");

    // "<@123456789012345678> `$2,500` (`25%`)"  ->  "123456789012345678", "2,500", "25"
    private static final Pattern PARTICIPANT = Pattern.compile("<@(\\d+)>.*?`\\$?([\\d,]+)`.*?\\(`(\\d+)%`\\)");

    // "💰 $1,000"  ->  "💰 ", "$1,000", ""
    // "🎫 2 Coupons"  ->  "🎫 ", "2", " Coupons"
    private static final Pattern REWARD_QUANTITY = Pattern.compile("([^\\d$]*)(\\$?[\\d,]+)(.*)");
    /** Splits on commas, but not the thousands separators inside a number. */
    private static final String REWARD_SEPARATOR = ",\\s*(?=[^\\d])";

    /**
     * Not instantiable: every method is static.
     */
    private ContractParser() {
    }

    /**
     * True if any text in the message, including inside sections, contains the type's name.
     */
    static boolean hasType(Message message, ContractType type) {
        if (message.getData().components().isAbsent()) {
            logger.info("hasType - components absent");
            return false;
        }
        for (ComponentData item : items(message)) {
            if (containsText(item, type.getName())) {
                return true;
            }
            if (item.type() == SECTION && children(item).stream().anyMatch(inner -> containsText(inner, type.getName()))) {
                return true;
            }
        }
        logger.info("hasType - no match found for '{}'", type);
        return false;
    }

    /** Parses a single contract (offer or active). Returns null if there is none. */
    static Contract parseContract(Message message) {
        Contract contract = null;
        for (String text : texts(items(message))) {
            if (contract == null && !text.contains("Active Contract")) {
                Matcher name = HEADING_NAME.matcher(text.trim());
                if (name.find()) {
                    contract = new Contract(name.group(1).trim(), null, null);
                }
            }
            if (contract == null) {
                continue;
            }

            Matcher progress = PROGRESS.matcher(text);
            if (progress.find()) {
                contract.setProgress((int) parseNumber(progress.group(1)));
                contract.setTotal((int) parseNumber(progress.group(2)));
            }

            for (String line : text.split("\n")) {
                parseDetailLine(contract, line);
            }

            if (text.contains("Active Effects") || text.contains("Contract Effects")) {
                for (String line : text.split("\n")) {
                    parseEffectLine(contract, line);
                }
            }
        }
        return contract;
    }

    /**
     * Reads rewards, reputation, objective and progress from one line into the contract.
     */
    private static void parseDetailLine(Contract contract, String line) {
        if (line.contains("Rewards:")) {
            contract.setRewards(line.replaceAll(".*\\*\\*Rewards:\\*\\*\\s*", "").trim());
            applyRep(contract, REP, line);
        }
        if (line.contains("Reputation:")) {
            applyRep(contract, REPUTATION, line);
        }
        if (line.contains("Objective:")) {
            contract.setObjective(line.replaceAll(".*\\*\\*Objective:\\*\\*\\s*", "").trim());
            Matcher total = OBJECTIVE_TOTAL.matcher(line);
            if (total.find()) {
                contract.setTotal((int) parseNumber(total.group(1)));
            }
        }
        // Active contracts have no objective line, so the progress text stands in for it.
        if (line.contains("Progress:")) {
            contract.setObjective(line.replaceAll(".*\\*\\*Progress:\\*\\*\\s*", "").trim());
        }
    }

    /**
     * Applies one buff line, such as "**+50%** Work Payout", as a multiplier on the contract.
     */
    private static void parseEffectLine(Contract contract, String line) {
        Matcher effect = EFFECT.matcher(line.trim());
        if (!effect.find()) {
            return;
        }
        double multiplier = 1 + (Integer.parseInt(effect.group(1)) / 100.0);
        String type = effect.group(2).trim();
        switch (type) {
            case "Work Payout":
                contract.setWorkBuff(multiplier);
                break;
            case "Work Cooldown":
                contract.setWorkCoolDown(multiplier);
                break;
            case "Tips Payout":
                contract.setTipsBuff(multiplier);
                break;
            case "Tips Cooldown":
                contract.setTipsCoolDown(multiplier);
                break;
            case "Overtime Payout":
                contract.setOvertimeBuff(multiplier);
                break;
            case "Overtime Cooldown":
                contract.setOvertimeCoolDown(multiplier);
                break;
            case "Hourly Income":
                contract.setHourIncomeBuff(multiplier);
                break;
            default:
                logger.info("unknown effect type: {}", type);
        }
    }

    /** Parses the list of offers on the Catering Contracts screen. */
    static List<Contract> parseCateringContracts(Message message) {
        List<Contract> contracts = new ArrayList<>();
        for (ComponentData section : items(message)) {
            if (section.type() != SECTION) {
                continue;
            }
            for (String text : texts(children(section))) {
                Contract contract = parseOffer(text);
                if (contract != null) {
                    contracts.add(contract);
                }
            }
        }
        return contracts;
    }

    /**
     * Parses one offer block into a contract. Returns null if the name or objective is missing.
     */
    private static Contract parseOffer(String text) {
        String name = null;
        String objective = null;
        String rewards = null;
        int rep = 0;
        int total = 0;

        for (String rawLine : text.split("\n")) {
            String line = rawLine.trim();
            if (name == null && !line.startsWith("📌")) {
                name = firstGroup(BOLD_NAME, line);
            }
            if (objective == null) {
                objective = firstGroup(OBJECTIVE, line);
                if (objective != null) {
                    total = Integer.parseInt(objective.split("`")[1].replace(",", "").replace("$", ""));
                }
            }
            if (rewards == null) {
                rewards = firstGroup(REWARDS, line);
                if (rewards != null) {
                    String repText = firstGroup(REP, line);
                    rep = repText == null ? 0 : Integer.parseInt(repText);
                }
            }
        }
        if (name == null || objective == null) {
            return null;
        }
        logger.info("found contract: '{}' -> '{}', {}, {}", name, objective, rewards, rep);
        return new Contract(name, objective, rewards, rep, total);
    }

    /** Adds participants, reward lines and reputation to an active contract. */
    static void parseParticipantsAndRewards(Message message, Contract contract) {
        if (message.getData().components().isAbsent()) {
            return;
        }
        List<String[]> participants = new ArrayList<>(); // [userId, amount, percent]
        List<String> rewards = new ArrayList<>();

        for (String text : texts(items(message))) {
            if (text.contains("Participants")) {
                parseParticipants(text, contract, participants);
            }
            if (text.contains("Rewards:")) {
                for (String line : text.split("\n")) {
                    if (line.contains("Rewards:")) {
                        String list = line.replaceAll(".*\\*\\*Rewards:\\*\\*\\s*", "").trim();
                        for (String reward : list.split(REWARD_SEPARATOR)) {
                            rewards.add(reward.trim());
                        }
                    }
                    if (line.contains("Reputation:")) {
                        applyRep(contract, REP, line);
                    }
                }
            }
        }
        contract.setParticipants(participants);
        contract.setRewardList(rewards);
    }

    /**
     * Adds each participant as [userId, amount, percent of total], then an "Unclaimed" entry.
     * Note that its amount holds the claimed sum; only its percent is the unclaimed share.
     */
    private static void parseParticipants(String text, Contract contract, List<String[]> participants) {
        long claimed = 0;
        for (String line : text.split("\n")) {
            Matcher m = PARTICIPANT.matcher(line);
            if (m.find()) {
                long amount = parseNumber(m.group(2));
                claimed += amount;
                int percent = Math.toIntExact(amount * 100 / contract.getTotal());
                participants.add(new String[]{m.group(1), Long.toString(amount), Integer.toString(percent)});
            }
        }
        int unclaimedPercent = 100 - Math.toIntExact(claimed * 100 / contract.getTotal());
        participants.add(new String[]{"Unclaimed", Long.toString(claimed), Integer.toString(unclaimedPercent)});
    }

    /**
     * Turns the contract's reward string into typed rewards, skipping unknown types.
     */
    static List<Reward> parseRewards(Contract contract) {
        List<Reward> rewards = new ArrayList<>();
        if (contract.getRewards() == null || contract.getRewards().isEmpty()) {
            return rewards;
        }
        for (String raw : contract.getRewards().split(REWARD_SEPARATOR)) {
            String reward = raw.trim();
            Matcher m = REWARD_QUANTITY.matcher(reward);
            if (!m.find()) {
                continue;
            }
            int quantity = Integer.parseInt(m.group(2).replace("$", "").replace(",", ""));
            RewardType type = reward.contains("$")
                    ? RewardType.CASH
                    : RewardType.fromString(m.group(1) + m.group(3));
            if (type == null) {
                logger.info("unknown reward type for: {}", reward);
                continue;
            }
            rewards.add(new Reward(quantity, type));
        }
        return rewards;
    }

    /**
     * Returns the children of all top-level components, flattened into one list.
     */
    private static List<ComponentData> items(Message message) {
        List<ComponentData> items = new ArrayList<>();
        Possible<List<ComponentData>> top = message.getData().components();
        if (!top.isAbsent()) {
            top.get().forEach(component -> items.addAll(children(component)));
        }
        return items;
    }

    /**
     * A component's children, or an empty list if it has none.
     */
    private static List<ComponentData> children(ComponentData component) {
        return component.components().isAbsent() ? Collections.emptyList() : component.components().get();
    }

    /**
     * The content of every text component in the list.
     */
    private static List<String> texts(List<ComponentData> components) {
        return components.stream()
                .filter(c -> c.type() == TEXT_DISPLAY && !c.content().isAbsent())
                .map(c -> c.content().get())
                .collect(Collectors.toList());
    }

    /**
     * True if the component is a text component containing {@code needle}.
     */
    private static boolean containsText(ComponentData component, String needle) {
        return component.type() == TEXT_DISPLAY
                && !component.content().isAbsent()
                && component.content().get().contains(needle);
    }

    /**
     * The trimmed first capture group of the pattern, or null if it doesn't match.
     */
    private static String firstGroup(Pattern pattern, String input) {
        Matcher m = pattern.matcher(input);
        return m.find() ? m.group(1).trim() : null;
    }

    /**
     * Sets the contract's reputation if the pattern finds one in the line.
     */
    private static void applyRep(Contract contract, Pattern pattern, String line) {
        String rep = firstGroup(pattern, line);
        if (rep != null) {
            contract.setRep(Integer.parseInt(rep));
        }
    }

    /**
     * Parses a number with thousands separators, such as "1,000".
     */
    private static long parseNumber(String number) {
        return Long.parseLong(number.replace(",", ""));
    }
}