package com.niz;

import com.badlogic.ashley.core.EngineNiz;
import com.niz.game.GameLoopState;
import com.niz.game.commands.ScreenInput;
import com.niz.game.commands.CommandQueue;
import com.niz.game.commands.GameCommands;
import com.niz.game.events.GameEvents;

/** Game services attached to one simulation. */
public final class GameEngine extends EngineNiz {
    public final ScreenInput screenInput = new ScreenInput(this);
    public final GameLoopState loop = new GameLoopState();
    public final GameEvents events = new GameEvents();
    public final CommandQueue commandQueue = new CommandQueue(this);
    public final GameCommands commands = commandQueue;
}
