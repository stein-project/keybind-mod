/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Copyright (c) 2026 Breno Xavier
 */

package dev.xavier.stein.keybind;

import dev.xavier.stein.loader.api.Entities;
import dev.xavier.stein.loader.api.Keys;
import dev.xavier.stein.loader.api.ModConfig;
import dev.xavier.stein.loader.api.ModContext;
import dev.xavier.stein.loader.api.Page;
import dev.xavier.stein.loader.api.Screens;
import dev.xavier.stein.loader.api.Server;
import dev.xavier.stein.loader.api.SteinMod;
import dev.xavier.stein.loader.api.event.ClientTick;
import dev.xavier.stein.loader.api.event.Events;
import dev.xavier.stein.loader.api.event.GameStarted;
import dev.xavier.stein.loader.api.event.GameStopping;
import dev.xavier.stein.loader.api.event.KeyInput;
import dev.xavier.stein.loader.api.event.MouseInput;
import dev.xavier.stein.loader.api.event.ServerJoined;
import dev.xavier.stein.loader.api.event.ServerLeft;

import java.util.ArrayList;
import java.util.List;

/**
 * Chat messages and commands on a key: press F and the game sends "/home". Each bind has a key, an
 * optional modifier (Ctrl, Shift or Alt) and a text; the text may hold several messages separated
 * by "|", sent one after the other through a {@link MessageQueue}.
 *
 * <p>Fires only in the game, with no screen in front: with the chat or the Panel open the key
 * belongs to the text field. And only on the press: holding the key does not repeat.
 */
public final class SteinKeybind implements SteinMod {

    private final ModContext ctx = ModContext.of(this);
    private final ModConfig<KeybindConfig> config = ctx.config(KeybindConfig.class);
    private final MessageQueue queue = new MessageQueue(() -> config.get().delayTicks);

    /** Registers the mod's listeners. */
    public SteinKeybind() {
        Events.on(GameStarted.class, e -> start());
        Events.on(
                KeyInput.Post.class,
                e -> {
                    if (e.down() && !e.repeat()) {
                        pressed(e.key());
                    }
                });
        Events.on(
                MouseInput.Post.class,
                e -> {
                    // Mouse buttons are key codes below zero in the game's key bindings.
                    if (e.button() >= 0 && e.down()) {
                        pressed(e.button() - 100);
                    }
                });
        Events.on(ClientTick.End.class, e -> queue.tick());
        Events.on(ServerJoined.class, e -> queue.reset());
        Events.on(ServerLeft.class, e -> queue.reset());
        Events.on(GameStopping.class, e -> config.save());
    }

    private void start() {
        KeybindConfig c = config.get();
        c.normalize();
        ctx.log().info("started (" + c.binds.size() + " binds)");
    }

    @Override
    public void onPage(Page page) {
        new KeybindPage(config, queue).build(page);
    }

    /**
     * A key pressed in the game. When the same key has a bind with a modifier and one without, only
     * the more specific one counts: Ctrl+F does not also send what is on F.
     */
    private void pressed(int key) {
        if (key == Keys.KEY_NONE || Screens.isOpen() || Entities.self() == null) {
            return;
        }
        // A bind is a chat macro: some servers (a large one among them) do not allow them, and
        // there nothing
        // fires while the player is on it; the binds themselves are kept.
        if (!Server.allows("chatMacros")) {
            return;
        }
        List<Bind> plain = new ArrayList<>();
        List<Bind> modified = new ArrayList<>();
        for (Bind b : config.get().binds) {
            if (b.key != key || b.text.isBlank()) {
                continue;
            }
            if (b.modifier == 0) {
                plain.add(b);
            } else if (b.modifierHeld()) {
                modified.add(b);
            }
        }
        for (Bind b : modified.isEmpty() ? plain : modified) {
            queue.add(b.text);
        }
        queue.pump();
    }
}
