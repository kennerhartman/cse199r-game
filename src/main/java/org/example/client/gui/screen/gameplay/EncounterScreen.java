package org.example.client.gui.screen.gameplay;

import org.example.player.PlayerCharacter;
import org.example.client.Client;
import org.example.client.gui.screen.Screen;
import org.example.loop.encounter.Encounter;

public abstract class EncounterScreen extends Screen {
    protected final PlayerCharacter player;
    protected Encounter encounter;

    public EncounterScreen(Client client) {
        this(client, new Encounter());
    }

    public EncounterScreen(Client client, Encounter encounter) {
        super(client);

        this.player = client.player.getCharacter();
        this.encounter = encounter;
    }
}
