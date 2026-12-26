package action;

import action.export.ExportUtils;
import action.reminder.EmbedAction;
import discord4j.common.util.Snowflake;
import discord4j.core.object.entity.Message;
import discord4j.core.object.emoji.Emoji;
import discord4j.discordjson.json.EmbedData;
import discord4j.discordjson.json.MemberData;
import discord4j.rest.http.client.ClientException;
import reactor.core.publisher.Mono;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


public class Left extends Action implements EmbedAction {


    String guildId;
    String param2;
    String log;
    String logPond;
    String hitThread;

    // "<@1234> removed <@4566> from the franchise"  ->  "4566"
    private static final Pattern REMOVED = Pattern.compile("removed <@!?(\\d+)>");
    // **New Shack** (<@1572095759292047388>) left the franchise.
    // "thisPerson (<@5678>) left the franchise"  ->  "5678"
    private static final Pattern LEFT = Pattern.compile("<@!?(\\d+)>\\)? left");

    public Left() {
        param = "has left the franchise!";
        param2 = "has been kicked from the franchise by";
        guildId = config.get("guildId");
        log = config.get("log");
        hitThread = config.get("hitThread");
        logPond = "1244264763010322483";
    }

    @Override
    public Mono<Object> doAction(Message message) {


        try {

            if (message.getChannelId().asString().equals(log)) {
                if (message.getContent().contains(param)|| message.getContent().contains(param2)) {
                    logger.info("Left franchise " + message.getContent());

                    String memberId = message.getContent().split("`")[1].split("]")[0].substring(1);

                    logger.info("Member left " + memberId);

                    MemberData memberData;
                    try {
                        deleteOldMessages(memberId);

                        memberData = client.getMemberById(Snowflake.of(guildId), Snowflake.of(memberId)).getData().block();

                        memberData.roles().forEach(id -> {
                            logger.info("Removed role " + id);
                            client.getGuildById(Snowflake.of(guildId)).removeMemberRole(
                                    Snowflake.of(memberId),
                                    Snowflake.of(id),
                                    "user kicked").block();
                        });
                    } catch (ClientException e) {
                        logger.info("user left the server " + memberId);
                    }

                    message.addReaction(Emoji.unicode("\uD83D\uDD2B")).block();

                    ExportUtils.removeMember("oui");
                    return Mono.empty();
                }
            }


            if (message.getChannelId().asString().equals(logPond)) {
                if (message.getContent().contains(param)|| message.getContent().contains(param2)) {
                    logger.info("Left franchise " + message.getContent());

                    String memberId = message.getContent().split("`")[1].split("]")[0].substring(1);

                    logger.info("Member left " + memberId);

                    MemberData memberData;
                    try {

                        memberData = client.getMemberById(Snowflake.of("1226485670923599902"), Snowflake.of(memberId)).getData().block();

                        memberData.roles().forEach(id -> {
                            logger.info("Removed role " + id);
                            client.getGuildById(Snowflake.of("1226485670923599902")).removeMemberRole(
                                    Snowflake.of(memberId),
                                    Snowflake.of(id),
                                    "user kicked").block();
                        });
                    } catch (ClientException e) {
                        logger.info("user left the server " + memberId);
                    }

                    message.addReaction(Emoji.unicode("\uD83D\uDD2B")).block();

                    return Mono.empty();
                }
            }

        } catch (Exception e) {
            printException(e);
        }

        return Mono.empty();
    }

    private void removeRoles(String memberId) {
        MemberData memberData;
        try {

            memberData = client.getMemberById(Snowflake.of("1226485670923599902"), Snowflake.of(memberId)).getData().block();

            memberData.roles().forEach(id -> {
                logger.info("Removed role " + id);
                client.getGuildById(Snowflake.of("1226485670923599902")).removeMemberRole(
                        Snowflake.of(memberId),
                        Snowflake.of(id),
                        "user kicked").block();
            });
        } catch (ClientException e) {
            logger.info("user left the server " + memberId);
        }
    }

    private void deleteOldMessages(String memberId) throws IOException {
        BufferedReader br = new BufferedReader(new FileReader(new File("hitlist.txt")));
        String line;
        logger.info("looking for hitlist message");
        while ((line = br.readLine()) != null) {
            String[] lines = line.split(",");
            if (lines[0].equals(memberId)) {
                try {
                    logger.info("trying to  deleted " + lines[1]);
                    client.getChannelById(Snowflake.of(hitThread)).message(Snowflake.of(lines[1])).delete("old Message").block();
                    logger.info("message deleted " + lines[1]);
                } catch (Exception e) {
                    logger.info("message already deleted");
                }
            }
        }
        br.close();
    }

    @Override
    public Mono<Object> handleEmbedAction(Message message, List<EmbedData> embedData) {
        try {
            if (message.getData().author().id().asString().equals(tacoBot)) {
                if (!embedData.isEmpty()) {
                    String title = embedData.get(0).title().toOptional().orElse("");
                    String description = embedData.get(0).description().toOptional().orElse("");

                    if (title.contains("Member removed")) {
                        removeMember(REMOVED, description, message);
                    } else if (title.contains("Member left")) {
                        removeMember(LEFT, description, message);
                    }
                }
            }
        } catch (Exception e) {
            printException(e);
        }
        return Mono.empty();
    }

    private void removeMember(Pattern pattern, String description, Message message) throws IOException {
        Matcher matcher = pattern.matcher(description);
        if (matcher.find()) {
            String memberId = matcher.group(1);
            logger.info("Removing member " + memberId);
            removeRoles(memberId);
            deleteOldMessages(memberId);

            message.addReaction(Emoji.unicode("\uD83D\uDD2B")).block();
        }
    }
}
