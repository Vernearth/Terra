package com.dfsek.terra.api.event.events.platform;

import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.event.events.Event;

public record PlatformReloadEvent(Platform platform, boolean isPost) implements Event {
}
