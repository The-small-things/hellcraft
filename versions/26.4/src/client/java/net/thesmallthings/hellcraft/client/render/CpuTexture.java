package net.thesmallthings.hellcraft.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureResources;

/**
 * A texture painted on the CPU (the minimap, the Map of Hell's tiles and close-up): pixels in a {@link NativeImage},
 * copied to the GPU by {@link #upload()}, drawn with {@link #blit}. 26.4 dropped vanilla's DynamicTexture, so this keeps
 * what Hellcraft used of it. Nearest filtering, clamped at the edges. A texture is let go only once the GPU is done with
 * the frames that drew it ({@code RenderSystem.queueFencedTask}).
 */
public final class CpuTexture implements AutoCloseable {
	private final String label;
	private final NativeImage pixels;
	private TextureResources gpu;
	private boolean written;

	public CpuTexture(String label, int width, int height, boolean clear) {
		this(label, new NativeImage(width, height, clear));
	}

	/** Takes the image; it is closed with the texture. */
	public CpuTexture(String label, NativeImage image) {
		this.label = label;
		this.pixels = image;
	}

	public NativeImage getPixels() {
		return pixels;
	}

	public int width() {
		return pixels.getWidth();
	}

	public int height() {
		return pixels.getHeight();
	}

	/** Copies the pixels to the GPU (render thread). */
	public void upload() {
		if (gpu == null) {
			gpu = TextureResources.from2dImage(() -> label, pixels, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
		} else {
			pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), gpu.texture());
		}
		written = true;
	}

	public void blit(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float u0, float u1, float v0, float v1) {
		if (!written) {
			upload();
		}
		g.blit(gpu.textureView(), gpu.sampler(), x0, y0, x1, y1, u0, u1, v0, v1);
	}

	@Override
	public void close() {
		TextureResources old = gpu;
		gpu = null;
		written = false;
		if (old != null) {
			RenderSystem.queueFencedTask(old::close);
		}
		pixels.close();
	}
}
