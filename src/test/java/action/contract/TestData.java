package action.contract;

import action.reminder.model.FlexStats;
import action.reminder.model.Profile;
import discord4j.core.object.entity.Message;
import discord4j.discordjson.json.ComponentData;
import discord4j.discordjson.json.MessageData;
import discord4j.discordjson.possible.Possible;

import java.util.Arrays;

import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Shared builders. If a model getter's type differs from what's assumed, fix it here. */
final class TestData {

    static Profile profile() {
        Profile profile = mock(Profile.class, RETURNS_DEEP_STUBS);
        when(profile.getName()).thenReturn("james");
        when(profile.getWorkIncome()).thenReturn(1000);
        when(profile.getTipsIncome()).thenReturn(100);
        when(profile.getOvertimeIncome()).thenReturn(5000);
        when(profile.getStatus().getWork()).thenReturn(10);
        when(profile.getStatus().getTips()).thenReturn(5);
        when(profile.getStatus().getOt()).thenReturn(30);
        return profile;
    }


    static Profile profileBob() {
        Profile profile = mock(Profile.class, RETURNS_DEEP_STUBS);
        when(profile.getName()).thenReturn("bob");
        when(profile.getWorkIncome()).thenReturn(1000);
        when(profile.getTipsIncome()).thenReturn(1000);
        when(profile.getOvertimeIncome()).thenReturn(1500);
        when(profile.getStatus().getWork()).thenReturn(6);
        when(profile.getStatus().getTips()).thenReturn(2);
        when(profile.getStatus().getOt()).thenReturn(30);
        return profile;
    }

    static FlexStats workStats(int totalWork) {
        FlexStats stats = mock(FlexStats.class);
        when(stats.getWork()).thenReturn((long) totalWork);
        return stats;
    }

    static ComponentData text(String content) {
        ComponentData data = mock(ComponentData.class);
        when(data.type()).thenReturn(10);
        when(data.content()).thenReturn(Possible.of(content));
        when(data.components()).thenReturn(Possible.absent());
        return data;
    }

    static ComponentData section(ComponentData... children) {
        return parent(9, children);
    }

    /** A message with one top-level container holding the given components. */
    static Message message(ComponentData... items) {
        ComponentData container = parent(17, items);
        MessageData data = mock(MessageData.class);
        when(data.components()).thenReturn(Possible.of(Arrays.asList(container)));
        Message message = mock(Message.class);
        when(message.getData()).thenReturn(data);
        return message;
    }

    private static ComponentData parent(int type, ComponentData... children) {
        ComponentData data = mock(ComponentData.class);
        when(data.type()).thenReturn(type);
        when(data.components()).thenReturn(Possible.of(Arrays.asList(children)));
        return data;
    }
}
