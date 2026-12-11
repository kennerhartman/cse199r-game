package org.example.player;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Objects;

public class Player {
//    TODO: Finish Player implementation
    private String username;
    private String password;
    private @Nullable PlayerCharacter character;
    private final ArrayList<PlayerCharacter> AllPlayerCharacters = new ArrayList<PlayerCharacter>();
    private int PlayerLevel;
    private int HighestLevelReached;
    private int TotalPlaythroughs;

    public Player() {
        this.PlayerLevel = 1;
        this.HighestLevelReached = 0;
        this.TotalPlaythroughs = 0;
    }

    public void createNewCharacter(String name) {
        createNewCharacter(name, "knight");
    }

    public void createNewCharacter(String name, String spriteId) {
        this.character = new PlayerCharacter(this, name, spriteId);
        AllPlayerCharacters.add(this.character);
    }

    public void loadPrevCharacter(String name, int level){
        for(PlayerCharacter character : AllPlayerCharacters){
            if(Objects.equals(character.getName(), name) & character.getLevel() == level){
                this.character = character;
            }else{
                System.out.println("Character information not found");
            }
        }
    }

    public String getUsername() {
        return this.username;
    }

    public @Nullable PlayerCharacter getCharacter() {
        return this.character;
    }

    public void setCharacter(PlayerCharacter character) {
        this.character = character;
    }
}
