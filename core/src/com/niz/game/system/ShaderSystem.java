package com.niz.game.system;

import com.niz.game.FrameSystem;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;

public class ShaderSystem extends FrameSystem {
	public final ShaderProgram shader;
	public final ShaderProgram charShader;

	public ShaderSystem(ShaderProgram shader) {
		this.shader = shader;
		this.charShader = shader;
	}
}
