package com.niz.game.item;

import com.badlogic.gdx.utils.IntMap;
import com.niz.world.blocks.Blocks;
import com.niz.game.component.Race;

public final class ItemDefinitions {
	public static final IntMap<ItemDef> defs = new IntMap<ItemDef>();
	public static Item defaultItem;

	private ItemDefinitions() {}

	public static void initItemDefs(){
		defaultItem = new Item();
		defaultItem.count = 10000000;
		defaultItem.durability = 1f;
		defaultItem.id = 0;
		
		
		ItemDef defaultDef = new ItemDef("(nothing)"){
			
			
		};
		
		Doing defaultDoing = new Doing("l");;
		defaultDoing.doingTypeIndex = Doing.TYPE_NOTHING;
		
		defaultDef.doings.add(defaultDoing );
		
		
		defs.put(0, defaultDef);
		
		
		ItemDef sword = new ItemDef("sword"){};
		sword.id = 16;		
		sword.doings.add(new Doing("throw (back hand)", Race.LIMB_BACK_HAND, Doing.TYPE_THROW));
		sword.doings.add(new Doing("throw (front hand", Race.LIMB_FRONT_HAND, Doing.TYPE_THROW));
		sword.doings.add(new Doing("throw (tail)", Race.LIMB_TAIL, Doing.TYPE_THROW));
		sword.doings.add(new Doing("slash", Race.BACK_ARM, Doing.TYPE_SLASH));
		defs.put(sword.id,  sword);
		
		ItemDef axe = new ItemDef("Axe"){};
		axe.id = 17;		
		axe.doings.add(new Doing("throw (back hand)", Race.LIMB_BACK_HAND, Doing.TYPE_THROW));
		axe.doings.add(new Doing("throw (front hand", Race.LIMB_FRONT_HAND, Doing.TYPE_THROW));
		axe.doings.add(new Doing("throw (tail)", Race.LIMB_TAIL, Doing.TYPE_THROW));
		defs.put(axe.id,  axe);
		
		ItemDef scimitar = new ItemDef("Scimitar"){};
		scimitar.id = 18;		
		scimitar.doings.add(new Doing("throw (back hand)", Race.LIMB_BACK_HAND, Doing.TYPE_THROW));
		scimitar.doings.add(new Doing("throw (front hand", Race.LIMB_FRONT_HAND, Doing.TYPE_THROW));
		scimitar.doings.add(new Doing("throw (tail)", Race.LIMB_TAIL, Doing.TYPE_THROW));
		defs.put(scimitar.id,  scimitar);
		
		ItemDef longsword = new ItemDef("Longsword"){};
		longsword.id = 19;		
		longsword.doings.add(new Doing("throw (back hand)", Race.LIMB_BACK_HAND, Doing.TYPE_THROW));
		longsword.doings.add(new Doing("throw (front hand", Race.LIMB_FRONT_HAND, Doing.TYPE_THROW));
		longsword.doings.add(new Doing("throw (tail)", Race.LIMB_TAIL, Doing.TYPE_THROW));
		defs.put(longsword.id,  longsword);
		
		ItemDef shortsword = new ItemDef("Shortsword"){};
		shortsword.id = 20;		
		shortsword.doings.add(new Doing("throw (back hand)", Race.LIMB_BACK_HAND, Doing.TYPE_THROW));
		shortsword.doings.add(new Doing("throw (front hand", Race.LIMB_FRONT_HAND, Doing.TYPE_THROW));
		shortsword.doings.add(new Doing("throw (tail)", Race.LIMB_TAIL, Doing.TYPE_THROW));
		defs.put(shortsword.id,  shortsword);
		
		ItemDef gun = new ItemDef("Gun"){};
		gun.id = 21;		
		gun.doings.add(new Doing("throw (back hand)", Race.LIMB_BACK_HAND, Doing.TYPE_THROW));
		gun.doings.add(new Doing("throw (front hand", Race.LIMB_FRONT_HAND, Doing.TYPE_THROW));
		gun.doings.add(new Doing("throw (tail)", Race.LIMB_TAIL, Doing.TYPE_THROW));
		defs.put(gun.id,  gun);
		
		ItemDef pickaxe = new ItemDef("Pickaxe"){};
		pickaxe.id = 22;		
		pickaxe.doings.add(new Doing("destroy(back hand)", Race.LIMB_BACK_HAND, Doing.TYPE_DESTROY, Doing.ARROW_PLACE));
		pickaxe.doings.add(new Doing("destroy(front hand)", Race.LIMB_FRONT_HAND, Doing.TYPE_DESTROY, Doing.ARROW_PLACE));
		pickaxe.doings.add(new Doing("destroy(tail)", Race.LIMB_TAIL, Doing.TYPE_DESTROY, Doing.ARROW_PLACE));
		pickaxe.doings.add(new Doing("destroy(mouth)", Race.LIMB_HEAD, Doing.TYPE_DESTROY, Doing.ARROW_PLACE));

		defs.put(pickaxe.id,  pickaxe);
		
		
		for (int i = 0; i < 8; i++){
			ItemDef blockParticle = new ItemDef("Pebble"){};
			blockParticle.id = 108+i;
			defs.put(blockParticle.id, blockParticle);
		}
		
		for (int i = 0; i < 8; i++){
			ItemDef blockParticle = new ItemDef("Dirt Clump"){};
			blockParticle.id = 100+i;
			defs.put(blockParticle.id, blockParticle);
		}
		
		
		//slope
		
		
		for (int i = 0; i < 8; i++){
			BlockPlaceDef slope = new BlockPlaceDef("Dirt Slope");
			slope.id = 24+i;
			slope.blockID = Blocks.SLOPE + i*64;
			defs.put(slope.id, slope);
		}
		
		for (int i = 0; i < 8; i++){
			
			BlockPlaceDef item = new BlockPlaceDef("Stone Block");
			item.id = i+32;
			item.blockID = Blocks.STONE + i*64;
			item.random = 8;
			defs.put(item.id, item);
		}
		
		for (int i = 0; i < 8; i++){
			
			BlockPlaceDef item = new BlockPlaceDef("Dirt Block");
			item.id = i+40;
			item.blockID = Blocks.DIRT + i*64;
			item.random = 8;
			defs.put(item.id, item);
		}
		
		BlockPlaceDef water = new BlockPlaceDef("Water Block");
		water.id = 14;
		water.blockID = Blocks.WATER;
		water.random = 0;
		defs.put(water.id, water);
		
		BlockPlaceDef lava = new BlockPlaceDef("Lava Block");
		lava.id = 15;
		lava.blockID = Blocks.LAVA+12;
		lava.random = 0;
		defs.put(lava.id, lava);
		
		
		
	}
}
