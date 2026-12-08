package com.jykito.industrialcore.api.client;

import com.jykito.industrialcore.IndustrialCore;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Socket faces of an add-on's port blocks in formed late machines (client, API 4).
 * <p>
 * A port block (a {@code MultiblockPortBlock}) standing concealed in a socket of a machine drawn piece by piece by the
 * Voltex renderer (Voltex's late machines, the cryo chamber, the miner, the industrial miner, the electromagnet, and
 * add-on machines on {@link FramedMachines}) shows a face in the socket's recess. Voltex's own ports, and the ports an
 * export lists in the machine's live data, have faces of their own there; any other port shows the plain face of its
 * role (input, output, energy, heat). A face registered here for the port block is drawn in its place, on every such
 * machine, Voltex's included, except the add-on's own machines whose live data (its texture in the add-on's namespace)
 * already has a face for that block: they keep the face their export drew. What the renderer takes, in this order: the
 * machine's live data for the block when both are the add-on's own, else the face registered here for the block's full
 * id, then the machine's live data for the block, then the face of the block's role.
 * <p>
 * The face is drawn where and as the built-in faces are: on the socket's recess quads, in the cell's light with the face
 * shade the chunk gives, upright as seen from outside, turned with the machine. Its texture is a 16 x 16 texture on the
 * block atlas: its inner 14 x 14 texels (1 to 14 each way) fill the 14 x 14 recess texel for texel, as the built-in faces
 * take the inner 14 x 14 of the port blocks' own textures; the outer ring is where the socket's frame stands and is not
 * drawn, so the port block's own block texture can serve as it is. The glow texture, if given, is drawn over it at full
 * light without shade, as the lit texels of the built-in faces are; keep it transparent where the face should show. Like
 * the built-in port faces it stands still whether the machine works or not, its glow lit in both; an animated texture
 * ({@code .mcmeta}) runs on the atlas's own clock. The built-in faces are recoloured to each machine's casing by the
 * export; a face given here keeps its own colours.
 * <p>
 * A texture under the add-on's {@code textures/block/} is on the block atlas by itself (the vanilla atlas source
 * {@code assets/minecraft/atlases/blocks.json} takes that whole folder), so {@code mymod:block/advanced_input_port} is
 * {@code assets/mymod/textures/block/advanced_input_port.png}. A texture elsewhere needs an atlas source of the add-on's
 * own; a missing one shows as the missing texture.
 * <p>
 * Register from the add-on's client setup ({@code FMLClientSetupEvent}), once per port block:
 * <pre>{@code
 * PortFaces.register(
 *         ResourceLocation.fromNamespaceAndPath("mymod", "advanced_input_port"),             // the port block's id
 *         ResourceLocation.fromNamespaceAndPath("mymod", "block/advanced_input_port"),       // its face
 *         ResourceLocation.fromNamespaceAndPath("mymod", "block/advanced_input_port_glow")); // its lit part, or null
 * }</pre>
 * Registering is thread safe (client setup runs mods in parallel; the renderer reads on the render thread) and
 * idempotent: the same face again changes nothing, a different one replaces it with a warning in the log. This class
 * holds only ids and loads no client class, so calling it on a dedicated server is harmless (nothing is drawn there).
 */
public final class PortFaces {

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * The face of a port block in a socket.
     *
     * @param texture the face, a 16 x 16 texture on the block atlas
     * @param glow    its lit part, drawn over it at full light, or null
     */
    public record Face(ResourceLocation texture, @Nullable ResourceLocation glow) {
        public Face {
            Objects.requireNonNull(texture, "texture");
        }
    }

    private static final Map<ResourceLocation, Face> FACES = new ConcurrentHashMap<>();

    private PortFaces() {}

    /**
     * Gives an add-on's port block a socket face of its own (see the class doc).
     *
     * @param port    the port block's full registry id ({@code mymod:advanced_input_port}), a {@code MultiblockPortBlock}
     * @param texture the face, a 16 x 16 texture on the block atlas ({@code mymod:block/advanced_input_port})
     * @param glow    its lit part, drawn over it at full light, or null
     * @throws NullPointerException     if {@code port} or {@code texture} is null
     * @throws IllegalArgumentException for a Voltex port block: Voltex's own faces cannot be replaced
     */
    public static void register(ResourceLocation port, ResourceLocation texture, @Nullable ResourceLocation glow) {
        Objects.requireNonNull(port, "port");
        Objects.requireNonNull(texture, "texture");
        if (IndustrialCore.MODID.equals(port.getNamespace()))
            throw new IllegalArgumentException("a Voltex port block keeps its own face: " + port);
        Face face = new Face(texture, glow);
        Face before = FACES.put(port, face);
        if (before != null && !before.equals(face))
            LOGGER.warn("Socket face of port block {} replaced: {} -> {}", port, before, face);
    }

    /** The face registered for the port block with this id, or null (also for a null id). */
    public static @Nullable Face get(@Nullable ResourceLocation port) {
        return port == null ? null : FACES.get(port);
    }
}
