package action.reminder;

import action.Action;
import action.GiveawayAdd;
import action.reminder.model.Profile;
import action.reminder.model.Reminder;
import action.reminder.model.ReminderSettings;
import action.reminder.model.TeamEvent;
import action.sm.CleanUp;
import discord4j.common.util.Snowflake;
import discord4j.core.DiscordClient;
import discord4j.core.GatewayDiscordClient;
import discord4j.core.object.entity.Message;
import discord4j.discordjson.json.MessageData;
import discord4j.discordjson.json.ReactionData;
import discord4j.rest.entity.RestChannel;
import reactor.core.publisher.Mono;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static action.reminder.ReminderType.*;

public class DoReminder extends Action {

    String tacoBot = "490707751832649738";
    List<String> watchChannels;
    String giveawayChannel;
    String recruiter;

    public DoReminder(GatewayDiscordClient gateway, DiscordClient client) {
        this.client = client;
        this.gateway = gateway;
        guildId = config.get("guildId");
        recruiter = config.get("recruiter");
        watchChannels = Arrays.asList(config.get("watchChannels").split(","));
        giveawayChannel = config.get("giveawayChannel");
    }

//    ScheduledExecutorService executorService = Executors.newScheduledThreadPool(20);

    private static final ScheduledExecutorService executorService =
            Executors.newScheduledThreadPool(30, new ThreadFactory() {

                private final AtomicInteger threadNumber =
                        new AtomicInteger(1);

                @Override
                public Thread newThread(Runnable r) {
                    Thread thread = new Thread(r);
                    thread.setName("DoReminders-" + threadNumber.getAndIncrement());
                    return thread;
                }
            });

    DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");




    /**
     * if reminder less than 1min, schedule
     * else
     * do nothing
     * <p>
     * have a scheduler running. every 60 sec check 90sec, 20 in the past 70 in the future. Only load reminders that are not locked
     * reminder table, add locked column
     * when picked up the reminder, set locked
     * <p>
     * on startup load all tasks, even locked one
     *
     * @param reminder
     */
    public void runReminder(Reminder reminder) {
        runReminder(reminder, new ArrayList<>());
    }

    public void runReminder(Reminder reminder, List<Reminder> combinedBoostReminders) {
        try {
            Runnable taskWrapper = new Runnable() {

                @Override
                public void run() {
                    String originalName = Thread.currentThread().getName();
                    try {
                        Thread.currentThread().setName(
                                "DoReminders-id-" + reminder.getId()
                        );

                        logger.info("running reminder");
                        remind(reminder, combinedBoostReminders);
                    }finally {
                        Thread.currentThread().setName(originalName);
                    }
                }

            };

            LocalDateTime now = LocalDateTime.now().minusMinutes(10);
            LocalDateTime reminderTime = reminder.getTime().toLocalDateTime();
            if (now.isBefore(reminderTime)) {
                Duration delay = Duration.between(LocalDateTime.now(), reminderTime);

                if (delay.getSeconds() < 70) {
                    logger.info("reminder for " + reminder.getName() + " at " + formatter.format(reminderTime) + " of " + reminder.getType().getName() + " sleep for " + delay.getSeconds());

                    ReminderUtils.lockReminder(reminder);
                    for (Reminder boostReminder : combinedBoostReminders) {
                        ReminderUtils.lockReminder(boostReminder);
                    }
                    executorService.schedule(taskWrapper, delay.getSeconds(), TimeUnit.SECONDS);
                } else {
                    ReminderUtils.unlockReminder(reminder);
                    for (Reminder boostReminder : combinedBoostReminders) {
                        ReminderUtils.unlockReminder(boostReminder);
                    }
                }
            } else {
                logger.info("deleting old reminder");
                {
                    ReminderUtils.deleteReminder(reminder.getName(), reminder.getType());
                }
            }
        } catch (Exception e) {
            printException(e);

        }

    }

    private void remind(Reminder reminder, List<Reminder> combinedBoostReminders) {

        logger.info("Doing reminder for " + reminder.getName() + " of " + reminder.getType().getName());
        // check that reminder still exists in the db

//        List<Reminder> dbReminder = ReminderUtils.loadReminder(reminder);
//        if (dbReminder.size() == 0) {
//            logger.info("Reminder already deleted");
//            return;
//        }
//        if (reminder.getId() != -1) {
//            // this means we have an id, make sure its still in the db otherwise do nothing
//            List<Reminder> idReminder = ReminderUtils.loadReminder(reminder.getId());
//            if (idReminder.size() == 0) {
//                logger.info("Reminder id already deleted");
//                return;
//            }
//        }
//
//        boolean inDB = false;
//        for (Reminder rem : dbReminder) {
//            if (rem.getTime().equals(reminder.getTime())) {
//                inDB = true;
//            }
//        }
//        if (!inDB) {
//            logger.info("Reminder not in database, should be done already");
//            return;
//        }



        String msg = defaultReact + " Boo {ping} go do {cmd}!";
        boolean groupReminder = false;
        if (
                //franchise
                reminder.getType() == rewards
                || reminder.getType() == menu
                || reminder.getType() == training
                || reminder.getType() == survey
                || reminder.getType() == incentives
                || reminder.getType() == franchiseTasks
                || reminder.getType() == importData
                //event
                || reminder.getType() == flyers
                || reminder.getType() == twirler
                || reminder.getType() == refreshments
                || reminder.getType() == music
                || reminder.getType() == festival
                || reminder.getType() == eventClean
        ) {
            groupReminder = true;
        }

        Profile profile = ReminderUtils.loadProfileById(reminder.getName());
        if (!profile.getEnabled() && !groupReminder) {
            logger.info("Profile {} is not enabled", profile.getName());
            ReminderUtils.deleteReminder(reminder);
            return;
        }

        //if shas sleep, check in sleep time
        //if in sleep time move reminder to end of sleep time

        if (!groupReminder && profile.getSleepEnd() != null && profile.getSleepStart() != null) {
            LocalTime start = profile.getSleepStart().toLocalTime();
            LocalTime end = profile.getSleepEnd().toLocalTime();

            LocalTime now = LocalTime.now();

            if (start.isBefore(now)) {
                if (start.isBefore(end)) {
                    if (end.isAfter(now)) {
                        // start at 20, end at 24, time 22
                        //in range
                        LocalDateTime newTime = LocalDateTime.now();
                        long seconds = now.until(end, ChronoUnit.SECONDS);
                        newTime = newTime.plusSeconds(seconds);

                        ReminderUtils.addReminder(profile.getName(), reminder.getType(), Timestamp.valueOf(newTime), reminder.getChannel());
                        return;

                    }
                } else {
                    // start at 20, end at 4, time 22
                    //in range

                    //get time to 24h
                    //get time from 0 to end
                    LocalTime midnight = LocalTime.of(24, 0);
                    LocalTime morning = LocalTime.of(0, 0);
                    long seconds = now.until(midnight, ChronoUnit.SECONDS);
                    //add time until midnight
                    LocalDateTime newTime = LocalDateTime.now();
                    newTime = newTime.plusSeconds(seconds);

                    //add time from midnight until end of sleep
                    seconds = morning.until(end, ChronoUnit.SECONDS);
                    newTime = newTime.plusSeconds(seconds);

                    ReminderUtils.addReminder(profile.getName(), reminder.getType(), Timestamp.valueOf(newTime), reminder.getChannel());
                    return;
                }
            }
            if (end.isAfter(now)) {
                if (start.isAfter(end)) {
                    // start at 20, end at 4, time 2
                    //in range
                    LocalDateTime newTime = LocalDateTime.now();
                    long seconds = now.until(end, ChronoUnit.SECONDS);
                    newTime = newTime.plusSeconds(seconds);

                    ReminderUtils.addReminder(profile.getName(), reminder.getType(), Timestamp.valueOf(newTime), reminder.getChannel());
                    return;
                }
            }
        }

        ReminderSettings reminderSettings = ReminderUtils.loadReminderSettings(profile.getName());
        if (reminderSettings == null) {
            reminderSettings = new ReminderSettings(profile.getName(), true, true, false, true, true, true, true, true, 1, 1, 1);
        }


        if (profile.getMessage() != null && profile.getMessage().length() > 5) {
            msg = profile.getMessage();
        }
        boolean hasTask = false;
        if (msg.contains("{task}")) {
            hasTask = true;
        }
        if (reminder.getType() == rewards
                || reminder.getType() == menu
                || reminder.getType() == training
                || reminder.getType() == survey
                || reminder.getType() == incentives
                || reminder.getType() == franchiseTasks
                ||reminder.getType() == importData
        ) {

            if (hasPermission(profile.getName(), Long.parseLong(recruiter))) {
                msg = msg.replace("{ping}", "<@&" + recruiter + ">");
                if (reminder.getType() != importData) {
                    if (reminder.getType() == franchiseTasks) {
                        // post in the office channel
                        reminder.setChannel("841078057565814845");
                    } else {
                        reminder.setChannel("842352482034515998");
                    }
                }
            }

        } else {
            if (reminder.getType() == eventClean
                    ||
                    reminder.getType() == flyers ||
                    reminder.getType() == twirler ||
                    reminder.getType() == refreshments ||
                    reminder.getType() == music ||
                    reminder.getType() == festival
            ) {
                TeamEvent teamEvent = ReminderUtils.loadTeamEvent(reminder.getName());
                if (teamEvent == null) {
                    msg = msg.replace("{ping}", "<@" + reminder.getName() + ">");
                } else {
                    String pings = "<@" + teamEvent.getId1() + "> ";
                    if (teamEvent.getId2() != null) {
                        pings += "<@" + teamEvent.getId2() + "> ";
                    }
                    if (teamEvent.getId3() != null) {
                        pings += "<@" + teamEvent.getId3() + "> ";
                    }
                    if (teamEvent.getId4() != null) {
                        pings += "<@" + teamEvent.getId4() + "> ";
                    }

                    msg = msg.replace("{ping}", pings);
                    reminder.setChannel(teamEvent.getReminder());
                }
            } else {

                if (profile.getDnd()) {
                    msg = msg.replace("{ping}", profile.getUserName());
                } else {
                    msg = msg.replace("{ping}", "<@" + reminder.getName() + ">");
                }
            }
        }

        if (!reminder.getType().boost) {
            msg = msg.replace("{task}", reminder.getType().getName());
        }

        String command = "";
        boolean doReminder = true;

        switch (reminder.getType()) {
            case grind:
                command = "</work:1203826210250166292>";
                msg = "**1 MIN GRIND STREAK WARNING!!**\n" + msg;
                doReminder = reminderSettings.isGrind();

                for (Reminder dbReminders : ReminderUtils.loadReminder(reminder.getName())) {
                    // there is a db reminder for work, so we can skip the grind reminder
                    if (dbReminders.getType().equals(work)) {
                        doReminder = false;
                    }
                }
                break;
            case work:
                command = "</work:1203826210250166292>";
                doReminder = reminderSettings.isWork();
                break;
            case ot:
                command = "</overtime:1203826204356911104>";
                doReminder = reminderSettings.isOvertime();
                break;
            case tips:
                command = "</tips:1203826208383696957>";
                doReminder = reminderSettings.isTip();
                break;
            case vote:
                command = "</vote link:1203826209532682312>";
                doReminder = reminderSettings.isVote();
                break;
            case clean:
                command = "</clean:1203826195511250967>";
                doReminder = reminderSettings.isClean();
                break;
            case daily:
                command = "</daily:1203826197352677416>";
                doReminder = reminderSettings.isDaily();
                break;
            case gift:
                command = "</gift:1006354977847001160>";
                break;
            case importData:
                command = "</franchise memberdata export:1203826199344980019>";
                break;
            case franchiseTasks:
                command = "</franchise tasks view:1203826199344980019>";
                break;
            case postAd:
                command = reminder.getType().getName() + " <#663937997313540128> </postad:1077546065559035964>";
                break;
            case eventClean:
                command = "</event clean:1203826198040420452>";
                break;

            case flyers:
            case twirler:
            case refreshments:
            case music:
            case festival:
                //load team members
                command = reminder.getType().getName() + "</event boosts:1203826198040420452>";
                if (!hasTask) {
                    command = command + " **" + reminder.getType().getName() + "**";
                }
                break;
                // franchise boosts
                case rewards:
                case menu:
                case training:
                case survey:
                case incentives:
                command = reminder.getType().getName() + "</franchise shop:1203826199344980019>";
                if (!hasTask) {
                    command = command + " **" + reminder.getType().getName() + "**";
                }
                break;
            default:
                //boosts off cooldown
//                StringBuilder boostCommand = new StringBuilder();
//                String join = "";
//                for (Reminder boostReminder : combinedBoostReminders) {
//                    boostCommand.append(join)
//                            .append(boostReminder.getName())
//                            .append(" at ")
//                            .append(CreateBoostReminder.getBoost(boostReminder.getType().getName()).getLocation().getName());
//
//                    join = ", ";
//                }



                // Group reminders by location
                Map<String, List<Reminder>> remindersByLocation = combinedBoostReminders.stream()
                        .sorted(Comparator.comparingInt(r -> CreateBoostReminder.getBoost(r.getType().getName()).getLocation().getOrder()))
                        .collect(Collectors.groupingBy(
                                r -> CreateBoostReminder.getBoost(r.getType().getName()).getLocation().getPrintName(),
                                LinkedHashMap::new, // preserves insertion order
                                Collectors.toList()
                        ));

                StringBuilder boostCommand = new StringBuilder();
                String locationJoin = "\n";

                for (Map.Entry<String, List<Reminder>> entry : remindersByLocation.entrySet()) {
                    String location = entry.getKey();
                    List<Reminder> reminders = entry.getValue();

                    boostCommand.append(locationJoin).append("**").append(location).append("**").append(" - ");

                    // Join boost names for this location
                    String boosts = reminders.stream()
                            .map(r -> r.getType().getName())
                            .collect(Collectors.joining(", "));

                    boostCommand.append(boosts);

                }
                //something like this
                // Location 1: Boost A, Boost B, Boost C, Boost D, Boost E | Location 2: Boost X, Boost Y


                command = "</shop:1203826207414554696> at " + boostCommand;
                doReminder = reminderSettings.isBoost();
                String task = "Boosts";
                if (!msg.contains("{cmd}")) {
                    task = boostCommand.toString();
                }
                msg = msg.replace("{task}", task);

        }

        msg = msg.replace("{cmd}", command);


//        remindCatnip(reminder, profile, msg);



        //only do reminder if its been enabled
        if (doReminder) {
            if (profile.getDmReminder()) {
                String finalMsg = "**Reminder from <#" + reminder.getChannel() + ">** \r\n" + msg;
                gateway.getUserById(Snowflake.of(profile.getName())).block().getPrivateChannel().flatMap(channel -> {
                    channel.createMessage(finalMsg).block();
                    logger.info("sent DM");
                    return Mono.empty();
                }).block();
            } else {
                client.getChannelById(Snowflake.of(reminder.getChannel())).createMessage(msg).block();
            }
            if (reminder.getType() == ReminderType.gift || reminder.getType() == grind) {
                //for gifts only delete that reminder
                ReminderUtils.deleteReminder(reminder);
            } else {
                ReminderUtils.deleteReminder(reminder.getName(), reminder.getType());
                for (Reminder boostReminder : combinedBoostReminders) {
                    ReminderUtils.deleteReminder(boostReminder);
                }
            }
        }
    }

    private void remindCatnip(Reminder reminder, Profile profile, String msg) {
        if (reminder.getName().equals("844458414586724362") && reminder.getType() == tips) {
            gateway.getUserById(Snowflake.of("799569881108447262")).block().getPrivateChannel().flatMap(channel -> {
                channel.createMessage("Hey <@799569881108447262>, triggers tip is ready! " + msg).block();
                logger.info("sent DM");
                return Mono.empty();
            }).block();
        }
    }

    public void startUp() {

        logger.info("Creating reminders on reboot");

        logger.info("Started");
        System.out.println("Started");
//        for (Reminder reminder : ReminderUtils.loadReminder()) {
//            runReminder(reminder);
//        }
        scheduleReminders(true);

        Runnable taskWrapper = new Runnable() {

            @Override
            public void run() {

                Thread.currentThread().setName(
                        "DoReminder Missed Messages"
                );
                logger.info("checking for missed messages");

                try {

                    watchChannels.forEach(channelId -> {

                        // add error handing around this
                        List<MessageData> messageDataList = getMessagesOfChannel(client.getChannelById(Snowflake.of(channelId)));

                        for (MessageData messageData : messageDataList) {
                            boolean reacted = false;
                            if (messageData.reactions().toOptional().isPresent()) {
                                for (ReactionData reaction : messageData.reactions().get()) {
                                    if (reaction.me()) {
                                        reacted = true;
                                    }
                                }
                            }

                            if (!reacted) {
                                CreateReminder createReminder = new CreateReminder();
                                createReminder.action(gateway, client);

                                createReminder.doAction(gateway.getMessageById(Snowflake.of(channelId), Snowflake.of(messageData.id())).block());
                            }
                        }
                    });


                    List<MessageData> messageDataList = getMessagesOfChannel(client.getChannelById(Snowflake.of(giveawayChannel)));

                    for (MessageData messageData : messageDataList) {
                        boolean reacted = false;
                        if (messageData.reactions().toOptional().isPresent()) {
                            for (ReactionData reaction : messageData.reactions().get()) {
                                if (reaction.me()) {
                                    reacted = true;
                                }
                            }
                        }

                        if (!reacted) {
                            GiveawayAdd giveawayAdd = new GiveawayAdd();
                            giveawayAdd.action(gateway, client);

                            giveawayAdd.doAction(gateway.getMessageById(Snowflake.of(giveawayChannel), Snowflake.of(messageData.id())).block());
                        }
                    }


                    messageDataList = getMessagesOfChannel(client.getChannelById(Snowflake.of("1360632309174370325")));

                    for (MessageData messageData : messageDataList) {
                        boolean reacted = false;
                        if (messageData.content().contains("1360718731226910742")) {
                            reacted = true;
                        }

                        if (!reacted) {
                            CleanUp cleanUp = new CleanUp();
                            cleanUp.action(gateway, client);

                            cleanUp.doAction(gateway.getMessageById(Snowflake.of("1360632309174370325"), Snowflake.of(messageData.id())).block());
                        }
                    }
                } catch (Exception e) {
                    printException(e);

                }

                while (true) {
                    try {
                        logger.info("Sleeping for 60sec until next reminder check");
                        Thread.sleep(60000);
                        logger.info("doing reminder check");
                        scheduleReminders(false);
                    } catch (Throwable e) {
                        printException(e);
                    }
                }

            }

        };

        executorService.schedule(taskWrapper, 15, TimeUnit.SECONDS);

    }

    public static List<MessageData> getMessagesOfChannel(RestChannel channel) {
        Snowflake time = Snowflake.of(Instant.now().minus(15, ChronoUnit.MINUTES));
        return channel.getMessagesAfter(time).collectList().block();
    }


    @Override
    public Mono<Object> doAction(Message message) {
        return Mono.empty();
    }

    public void scheduleReminders(boolean skipLock) {
        HashMap<String, List<Reminder>> boostReminders = new HashMap<>();
        List<Reminder> remindersDB;
        if (skipLock) {
            remindersDB = ReminderUtils.loadReminder();
        } else {
            remindersDB = ReminderUtils.loadReminderWindow();
        }

        for (Reminder reminder : remindersDB) {
            if (reminder.getType().boost) {
                if (!boostReminders.containsKey(reminder.getName())) {
                    boostReminders.put(reminder.getName(), new ArrayList<>());
                }
                boostReminders.get(reminder.getName()).add(reminder);
            } else {
                runReminder(reminder);
            }
        }
        for (Map.Entry<String, List<Reminder>> entry : boostReminders.entrySet()) {
            List<Reminder> reminders = entry.getValue();
            Reminder lastReminder = reminders.stream()
                    .max(Comparator.comparing(Reminder::getTime))
                    .orElse(null); // returns null if list is empty

            runReminder(lastReminder, reminders);
        }
    }

}
