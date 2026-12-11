package org.example.loop;

import org.example.loop.card.Card;
import org.example.loop.combat.CombatAction;

import java.util.List;

public record PlanningDraw(
        CombatAction source,
        List<Card> drawnCards
) {}