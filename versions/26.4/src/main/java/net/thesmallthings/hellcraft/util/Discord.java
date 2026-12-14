package net.thesmallthings.hellcraft.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.thesmallthings.hellcraft.HellcraftMod;
import net.thesmallthings.hellcraft.config.HellConfig;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Posts the server's news to a Discord channel through a webhook (config discordWebhook). Sent off the server thread, a
 * few lines at a time and at most one post every two seconds (Discord's limit for a webhook is about 30 a minute); waits
 * and tries again if Discord says to slow down. Nothing is sent unless the server sets a webhook.
 */
public final class Discord {
	private Discord() {
	}

	private static final int MAX_WAITING = 60;
	private static final int MAX_CHARS = 1900;
	private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
	private static boolean sending;
	private static boolean warned;
	private static HttpClient client;

	/** True if this looks like a Discord webhook's address. */
	static boolean valid(String url) {
		return url.matches("https://(?:(?:ptb|canary)\\.)?discord(?:app)?\\.com/api/webhooks/\\d+/[\\w-]+/?");
	}

	@org.jetbrains.annotations.Nullable
	private static String webhook() {
		String url = HellConfig.get().discordWebhook;
		if (url == null || url.isBlank()) {
			return null;
		}
		url = url.strip();
		if (!valid(url)) {
			if (!warned) {
				warned = true;
				HellcraftMod.LOGGER.warn("discordWebhook doesn't look like a Discord webhook (https://discord.com/api/webhooks/...): no news is posted");
			}
			return null;
		}
		return url;
	}

	/** Queues a line of news for Discord (dropped if no webhook is set, or if too many are waiting). */
	public static synchronized void post(String text) {
		if (webhook() == null) {
			return;
		}
		if (QUEUE.size() >= MAX_WAITING) {
			QUEUE.removeFirst();
		}
		QUEUE.addLast(text);
		pump();
	}

	private static synchronized void pump() {
		String url = webhook();
		if (sending || QUEUE.isEmpty() || url == null) {
			return;
		}
		StringBuilder content = new StringBuilder();
		java.util.List<String> lines = new java.util.ArrayList<>();
		while (!QUEUE.isEmpty() && content.length() + QUEUE.peekFirst().length() + 1 <= MAX_CHARS) {
			String line = QUEUE.removeFirst();
			lines.add(line);
			content.append(content.isEmpty() ? "" : "\n").append(line);
		}
		if (lines.isEmpty()) {
			// one line longer than a post: cut it
			String line = QUEUE.removeFirst();
			lines.add(line);
			content.append(line, 0, MAX_CHARS);
		}
		sending = true;
		send(url, content.toString()).whenComplete((response, error) -> {
			long wait = 2;
			synchronized (Discord.class) {
				if (error != null) {
					HellcraftMod.LOGGER.warn("Couldn't post the news to Discord: {}", error.toString());
				} else if (response.statusCode() == 429) {
					// slow down: the lines go back to the front of the queue
					for (int i = lines.size() - 1; i >= 0; i--) {
						QUEUE.addFirst(lines.get(i));
					}
					wait = 10;
				} else if (response.statusCode() >= 300) {
					HellcraftMod.LOGGER.warn("Discord refused the news ({}): {}", response.statusCode(), response.body());
				}
			}
			CompletableFuture.delayedExecutor(wait, TimeUnit.SECONDS).execute(() -> {
				synchronized (Discord.class) {
					sending = false;
					pump();
				}
			});
		});
	}

	private static CompletableFuture<HttpResponse<String>> send(String url, String content) {
		if (client == null) {
			client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
		}
		JsonObject body = new JsonObject();
		body.addProperty("content", content);
		body.addProperty("username", HellConfig.get().discordName);
		// never ping anyone, whatever a player's name or a line says
		JsonObject mentions = new JsonObject();
		mentions.add("parse", new JsonArray());
		body.add("allowed_mentions", mentions);
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
		return client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
	}

	/** /hellcraft debug discord: says whether a webhook is set, and posts a line to it if so. */
	public static String test() {
		String url = HellConfig.get().discordWebhook;
		if (url == null || url.isBlank()) {
			return "No Discord webhook is set. In Discord: Server Settings > Integrations > Webhooks > New Webhook, pick the channel, "
					+ "Copy Webhook URL; then /hellcraft config discordWebhook <the URL>.";
		}
		if (!valid(url.strip())) {
			return "discordWebhook doesn't look like a Discord webhook: it should start https://discord.com/api/webhooks/";
		}
		post("Hellcraft is connected: this channel will get the server's news.");
		return "Sent a test line to Discord (a warning in the server log if it didn't arrive).";
	}

	/** For the smoke test: which addresses count as webhooks. */
	public static String selfTest() {
		boolean good = valid("https://discord.com/api/webhooks/123456789012345678/abcDEF-ghi_jkl");
		boolean old = valid("https://discordapp.com/api/webhooks/1/x");
		boolean bad = valid("https://example.com/api/webhooks/1/x") || valid("http://discord.com/api/webhooks/1/x")
				|| valid("https://discord.com/api/webhooks/1/x?wait=true&thread_id=@everyone");
		return "Discord test: webhook=" + good + " discordapp=" + old + " other sites=" + bad;
	}
}
