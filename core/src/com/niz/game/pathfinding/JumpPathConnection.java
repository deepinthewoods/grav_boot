package com.niz.game.pathfinding;

public class JumpPathConnection extends PathConnection<PathNode> {

	public int key;
	public int index;
	public boolean isLeft;
	public boolean stand;

	public boolean isWallJump;

	@Override
	public void copyFrom(PathConnection<PathNode> other) {
		super.copyFrom(other);
		if (other instanceof JumpPathConnection) {
			JumpPathConnection jump = (JumpPathConnection) other;
			key = jump.key;
			index = jump.index;
			isLeft = jump.isLeft;
			stand = jump.stand;
			isWallJump = jump.isWallJump;
		}
	}
}
