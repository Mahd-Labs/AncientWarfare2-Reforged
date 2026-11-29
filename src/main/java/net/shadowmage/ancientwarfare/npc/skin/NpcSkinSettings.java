package net.shadowmage.ancientwarfare.npc.skin;

import net.minecraft.network.chat.Component;
import net.shadowmage.ancientwarfare.AncientWarfare;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import com.google.common.collect.ImmutableMap;
import net.shadowmage.ancientwarfare.core.network.NetworkHandler;
import net.shadowmage.ancientwarfare.core.network.PacketEntity;
import net.shadowmage.ancientwarfare.npc.AncientWarfareNPC;
import net.shadowmage.ancientwarfare.npc.entity.NpcBase;

import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

public class NpcSkinSettings {
	private static final ResourceLocation BASE_DEFAULT_TEXTURE = ResourceLocation.parse("ancientwarfare:textures/entity/npc/npc_default.png");
	public static final String PACKET_TAG_NAME = "skinSettings";
	private static final String PLAYER_NAME_TAG = "playerName";
	private static final String RANDOM_TAG = "random";
	private static final String NPC_TYPE_NAME_TAG = "npcTypeName";
	private static final String NPC_TYPE_SKIN_TAG = "npcTypeSkin";
	private static final String IS_ALEX_MODEL_TAG = "isAlexModel";
	/*
	 * The longest texts the spawn data readers take (deserializeFromBuffer): a longer one made every client that loaded
	 * the NPC fail to read it. Texts are cut to these when read from a save or a client and when written.
	 */
	private static final int MAX_PLAYER_NAME = 40;
	private static final int MAX_TYPE_NAME = 30;
	private static final int MAX_SKIN = 100;

	private static String cap(String text, int max) {
		return text.length() <= max ? text : text.substring(0, max);
	}

	private SkinType skinTypeSelected = SkinType.DEFAULT;
	private boolean playerSkinLoaded = false;
	private ResourceLocation playerSkin = null;
	private boolean playerSkinIsSlim = false;
	private String playerName = "";
	private boolean random = true;
	private String npcTypeName = "custom";
	private ResourceLocation npcTypeSkin = null;

	public boolean isAlexModel() {
		return isAlexModel;
	}

	public void setAlexModel(boolean alexModel) {
		isAlexModel = alexModel;
	}

	/*
	 * Slim arms (seen with Epic Fight): 30 of the 3606 pack skins
	 * are slim-arm (Alex) skins, and they were drawn on the wide-arm model by our renderer and by Epic Fight's alike,
	 * because the model followed only isFemale() / the alex flag. The client installs a check that looks at the texture
	 * itself once (arm pixels of a slim skin are transparent) and caches the answer per texture.
	 */
	public static java.util.function.Predicate<ResourceLocation> slimSkinCheck = texture -> false;

	public boolean renderFemaleModel(NpcBase npc) {
		if (skinTypeSelected == SkinType.DEFAULT) {
			return npc.isFemale() || slimSkinCheck.test(getTexture(npc));
		}
		if (skinTypeSelected == SkinType.NPC_TYPE) {
			return isAlexModel || slimSkinCheck.test(getTexture(npc));
		}
		//a player's own skin brings its arm shape (slim or wide) along
		//(read from the loaded skin: once it is found nothing is asked of the cache any more)
		return isAlexModel || skinTypeSelected == SkinType.PLAYER && playerSkinSlim();
	}

	private boolean isAlexModel = false;

	public ResourceLocation getTexture(NpcBase npc) {
		switch (skinTypeSelected) {
			case PLAYER:
				loadPlayerSkin();
				return playerSkin == null ? BASE_DEFAULT_TEXTURE : playerSkin;
			case NPC_TYPE:
				return random || npcTypeSkin == null ? NpcSkinManager.getNpcTexture(npcTypeName, npc.getIDForSkin()).orElse(BASE_DEFAULT_TEXTURE) : npcTypeSkin;
			case DEFAULT:
			default:
				return NpcSkinManager.getNpcTexture(npc.getNpcFullType(), npc.getIDForSkin()).orElse(BASE_DEFAULT_TEXTURE);
		}
	}

	public CompoundTag serializeNBT() {
		CompoundTag tag = new CompoundTag();
		tag.putString("skinTypeSelected", skinTypeSelected.getName());

		if (!playerName.isEmpty()) {
			tag.putString(PLAYER_NAME_TAG, playerName);
		}
		if (!random) {
			tag.putBoolean(RANDOM_TAG, false);
		}
		if (!npcTypeName.isEmpty()) {
			tag.putString(NPC_TYPE_NAME_TAG, npcTypeName);
		}
		if (npcTypeSkin != null) {
			tag.putString(NPC_TYPE_SKIN_TAG, npcTypeSkin.toString());
		}
		if (isAlexModel) {
			tag.putBoolean(IS_ALEX_MODEL_TAG, true);
		}

		return tag;
	}

	public void serializeToBuffer(RegistryFriendlyByteBuf buffer) {
		FriendlyByteBuf packetBuffer = new FriendlyByteBuf(buffer);
		packetBuffer.writeUtf(skinTypeSelected.getName());
		packetBuffer.writeUtf(cap(playerName, MAX_PLAYER_NAME), MAX_PLAYER_NAME);
		packetBuffer.writeBoolean(random);
		packetBuffer.writeUtf(cap(npcTypeName, MAX_TYPE_NAME), MAX_TYPE_NAME);
		packetBuffer.writeUtf(npcTypeSkin == null ? "" : cap(npcTypeSkin.toString(), MAX_SKIN), MAX_SKIN);
		packetBuffer.writeBoolean(isAlexModel);
	}

	public static NpcSkinSettings deserializeFromBuffer(RegistryFriendlyByteBuf buffer) {
		NpcSkinSettings skinSettings = new NpcSkinSettings();
		FriendlyByteBuf packetBuffer = new FriendlyByteBuf(buffer);
		skinSettings.skinTypeSelected = SkinType.byName(packetBuffer.readUtf(20));
		if (skinSettings.skinTypeSelected == SkinType.PLAYER) {
			skinSettings.playerName = packetBuffer.readUtf(MAX_PLAYER_NAME);
		} else {
			packetBuffer.readUtf(MAX_PLAYER_NAME);
		}
		if (skinSettings.skinTypeSelected == SkinType.NPC_TYPE) {
			skinSettings.random = packetBuffer.readBoolean();
			skinSettings.npcTypeName = packetBuffer.readUtf(MAX_TYPE_NAME);
			String skin = packetBuffer.readUtf(MAX_SKIN);
			if (!skinSettings.random) {
				skinSettings.npcTypeSkin = skin.isEmpty() ? null : net.shadowmage.ancientwarfare.core.util.RegistryTools.parseOrNull(skin);
			}
		} else {
			packetBuffer.readBoolean();
			packetBuffer.readUtf(MAX_TYPE_NAME);
			packetBuffer.readUtf(MAX_SKIN); //was 60, where the writer may write up to 100
		}
		skinSettings.isAlexModel = packetBuffer.readBoolean();
		return skinSettings;
	}

	/*
	 * Port defect fix (rc.2): 1.12 registered the skin pack files as dynamic textures "ancientwarfare:skinpack/<file>"
	 * and saved that name in the NPC's skin settings, so every NPC with a fixed skin in the 1.12 templates (235 skins,
	 * 1662 spawner and entity entries in 177 bundled templates) and in 1.12 or older port saves names it that way.
	 * The port's skins are the resources "ancientwarfare:skin_pack/<file>" with file names lower-cased and spaces
	 * turned into '_' (skin_pack/_renamed.txt); without this the texture was missing (magenta and black NPC).
	 */
	public static String upgradeLegacySkinName(String name) {
		String legacy = AncientWarfare.MOD_ID + ":skinpack/";
		if (name != null && name.startsWith(legacy)) {
			return AncientWarfare.MOD_ID + ":skin_pack/" + name.substring(legacy.length()).toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
		}
		return name;
	}

	public static NpcSkinSettings deserializeNBT(CompoundTag tag) {
		NpcSkinSettings skinSettings = new NpcSkinSettings();

		skinSettings.skinTypeSelected = SkinType.byName(tag.getString("skinTypeSelected"));

		if (tag.contains(PLAYER_NAME_TAG)) {
			skinSettings.playerName = cap(tag.getString(PLAYER_NAME_TAG), MAX_PLAYER_NAME);
		}
		if (tag.contains(RANDOM_TAG)) {
			skinSettings.random = tag.getBoolean(RANDOM_TAG);
		}
		if (tag.contains(NPC_TYPE_NAME_TAG)) {
			skinSettings.npcTypeName = cap(tag.getString(NPC_TYPE_NAME_TAG), MAX_TYPE_NAME);
		}
		if (tag.contains(NPC_TYPE_SKIN_TAG)) {
			skinSettings.npcTypeSkin = net.shadowmage.ancientwarfare.core.util.RegistryTools.parseOrNull(upgradeLegacySkinName(tag.getString(NPC_TYPE_SKIN_TAG)));
		}
		skinSettings.isAlexModel = tag.getBoolean(IS_ALEX_MODEL_TAG);
		return skinSettings;
	}

	public NpcSkinSettings minimizeData() {
		NpcSkinSettings skinSettings = new NpcSkinSettings();
		skinSettings.skinTypeSelected = skinTypeSelected;
		if (skinTypeSelected == SkinType.PLAYER) {
			skinSettings.playerName = playerName;

		} else if (skinTypeSelected == SkinType.NPC_TYPE) {
			skinSettings.random = random;
			skinSettings.npcTypeName = npcTypeName;
			if (!random) {
				skinSettings.npcTypeSkin = npcTypeSkin;
			}
		}
		if (skinTypeSelected != SkinType.DEFAULT) {
			skinSettings.isAlexModel = isAlexModel;
		}
		return skinSettings;
	}

	private void loadPlayerSkin() {
		if (!playerSkinLoaded) {
			Optional<ResourceLocation> plSkin = NpcSkinManager.getPlayerSkin(playerName);
			if (plSkin.isPresent()) {
				playerSkin = plSkin.get();
				playerSkinIsSlim = PlayerSkinCache.slim(playerName);
				playerSkinLoaded = true;
			}
		}
	}

	/* the loaded player skin's arms; false until it is loaded */
	private boolean playerSkinSlim() {
		loadPlayerSkin();
		return playerSkinLoaded && playerSkinIsSlim;
	}

	private void loadPlayerProfile(NpcBase npc) {
		Level world = npc.level();
		if (!world.isClientSide) {
			//Port notes: player profile lookup is not ported, see NpcSkinManager
		}
	}

	private void sendEntityPacket(NpcBase npc, Consumer<CompoundTag> setData) {
		PacketEntity pkt = new PacketEntity(npc);
		CompoundTag data = new CompoundTag();
		setData.accept(data);
		pkt.packetData.put(PACKET_TAG_NAME, data);
		NetworkHandler.sendToAllTracking(npc, pkt);
	}

		public String getDescription() {
		switch (skinTypeSelected) {
			case PLAYER:
				return Component.translatable("gui.ancientwarfarenpc.skin_info.player", playerName).getString();
			case NPC_TYPE:
				return random || npcTypeSkin == null ? npcTypeName + " " + Component.translatable("gui.ancientwarfarenpc.skin_info.npc_type_random").getString() : npcTypeSkin.toString().replace("ancientwarfare:skin_pack/", "").replace(".png", "");
			case DEFAULT:
			default:
				return Component.translatable("gui.ancientwarfarenpc.skin_info.default").getString();
		}
	}

	public void setSkinType(SkinType skinType) {
		this.skinTypeSelected = skinType;
	}

	public SkinType getSkinType() {
		return skinTypeSelected;
	}

	public String getPlayerName() {
		return playerName;
	}

	public void setPlayerName(String playerName) {
		this.playerName = playerName;
		playerSkinLoaded = false;
		playerSkin = null;
		playerSkinIsSlim = false;
	}

	public String getNpcTypeName() {
		return npcTypeName;
	}

	public void setNpcTypeName(String npcTypeName) {
		this.npcTypeName = npcTypeName;
	}

	public Optional<ResourceLocation> getNpcTypeSkin() {
		return Optional.ofNullable(npcTypeSkin);
	}

	public void resetNpcTypeSkin() {
		this.npcTypeSkin = null;
	}

	public void setNpcTypeSkin(ResourceLocation npcTypeSkin) {
		this.npcTypeSkin = npcTypeSkin;
	}

	public void setRandom(boolean random) {
		this.random = random;
	}

	public boolean isRandom() {
		return random;
	}

	public void onNpcSet(NpcBase npc) {
		loadPlayerProfile(npc);
	}

	public enum SkinType implements StringRepresentable {
		DEFAULT,
		PLAYER,
		NPC_TYPE;

		@Override
		public String getSerializedName() {
			return getName();
		}

		public String getName() {
			return name().toLowerCase();
		}

		private static final Map<String, SkinType> NAME_TYPE;

		static {
			ImmutableMap.Builder<String, SkinType> builder = new ImmutableMap.Builder<>();
			for (SkinType type : values()) {
				builder.put(type.getName(), type);
			}
			NAME_TYPE = builder.build();
		}

		public static SkinType byName(String name) {
			return NAME_TYPE.getOrDefault(name, DEFAULT);
		}
	}
}
