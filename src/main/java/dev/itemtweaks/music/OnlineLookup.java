package dev.itemtweaks.music;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Synced lyrics come from LRCLIB and missing cover art from the iTunes Search API. Neither needs a key. */
final class OnlineLookup {
	private static final String AGENT = "vrxbVisuals/1.0 (Minecraft mod; https://lrclib.net)";
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(6))
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();

	private OnlineLookup() {
	}

	static Lyrics lyrics(Track track) {
		try {
			String query = "artist_name=" + encode(firstArtist(track.artist()))
				+ "&track_name=" + encode(track.title())
				+ (track.album().isBlank() ? "" : "&album_name=" + encode(track.album()))
				+ (track.durationMs() > 0 ? "&duration=" + Math.round(track.durationMs() / 1000.0) : "");
			HttpResponse<String> exact = get("https://lrclib.net/api/get?" + query);
			if (exact.statusCode() == 200) {
				Lyrics lyrics = Lyrics.parse(field(JsonParser.parseString(exact.body()).getAsJsonObject(), "syncedLyrics"));
				if (!lyrics.isEmpty()) {
					return lyrics;
				}
			}
			String search = "track_name=" + encode(track.title()) + "&artist_name=" + encode(firstArtist(track.artist()));
			HttpResponse<String> found = get("https://lrclib.net/api/search?" + search);
			if (found.statusCode() == 200) {
				JsonArray results = JsonParser.parseString(found.body()).getAsJsonArray();
				Lyrics best = Lyrics.NONE;
				double bestGap = Double.MAX_VALUE;
				for (JsonElement element : results) {
					JsonObject result = element.getAsJsonObject();
					Lyrics lyrics = Lyrics.parse(field(result, "syncedLyrics"));
					if (lyrics.isEmpty()) {
						continue;
					}
					double gap = track.durationMs() > 0 && result.has("duration") && !result.get("duration").isJsonNull()
						? Math.abs(result.get("duration").getAsDouble() * 1000.0 - track.durationMs())
						: 0.0;
					if (gap < bestGap) {
						best = lyrics;
						bestGap = gap;
					}
				}
				if (bestGap < 8000.0) {
					return best;
				}
			}
		} catch (IOException | RuntimeException exception) {
			return Lyrics.NONE;
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		}
		return Lyrics.NONE;
	}

	static byte[] cover(Track track) {
		try {
			String url = deezerCover(track);
			if (url == null) {
				url = itunesCover(track);
			}
			return url == null ? null : bytes(url);
		} catch (IOException | RuntimeException exception) {
			return null;
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			return null;
		}
	}

	private static String deezerCover(Track track) throws IOException, InterruptedException {
		String query = "artist:\"" + firstArtist(track.artist()) + "\" track:\"" + track.title() + "\"";
		HttpResponse<String> response = get("https://api.deezer.com/search?limit=10&q=" + encode(query));
		if (response.statusCode() != 200) {
			return null;
		}
		JsonArray results = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("data");
		if (results == null) {
			return null;
		}
		for (JsonElement element : results) {
			JsonObject result = element.getAsJsonObject();
			JsonObject artist = result.getAsJsonObject("artist");
			JsonObject album = result.getAsJsonObject("album");
			if (artist == null || album == null) {
				continue;
			}
			String url = field(album, "cover_medium");
			if (matches(track, field(artist, "name"), field(result, "title")) && url != null && !url.isBlank()) {
				return url;
			}
		}
		return null;
	}

	private static String itunesCover(Track track) throws IOException, InterruptedException {
		String term = encode(firstArtist(track.artist()) + " " + track.title());
		HttpResponse<String> response = get("https://itunes.apple.com/search?entity=song&limit=10&term=" + term);
		if (response.statusCode() != 200) {
			return null;
		}
		JsonArray results = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("results");
		if (results == null) {
			return null;
		}
		for (JsonElement element : results) {
			JsonObject result = element.getAsJsonObject();
			String url = field(result, "artworkUrl100");
			if (matches(track, field(result, "artistName"), field(result, "trackName")) && url != null && !url.isBlank()) {
				return url.replace("100x100bb", "300x300bb");
			}
		}
		return null;
	}

	private static boolean matches(Track track, String foundArtistRaw, String foundTitleRaw) {
		String artist = simplify(firstArtist(track.artist()));
		String title = simplify(track.title());
		String foundArtist = simplify(foundArtistRaw);
		String foundTitle = simplify(foundTitleRaw);
		boolean artistMatches = !artist.isEmpty() && !foundArtist.isEmpty() && (foundArtist.contains(artist) || artist.contains(foundArtist));
		boolean titleMatches = !title.isEmpty() && !foundTitle.isEmpty() && (foundTitle.startsWith(title) || title.startsWith(foundTitle));
		return artistMatches && titleMatches;
	}

	static byte[] art(String location) throws IOException, InterruptedException {
		if (location == null || location.isBlank()) {
			return null;
		}
		if (location.startsWith("http://") || location.startsWith("https://")) {
			return bytes(location);
		}
		Path path = location.startsWith("file://") ? Path.of(URI.create(location)) : Path.of(location);
		return Files.isRegularFile(path) ? Files.readAllBytes(path) : null;
	}

	private static byte[] bytes(String url) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).header("User-Agent", AGENT).GET().build();
		HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
		return response.statusCode() == 200 ? response.body() : null;
	}

	private static HttpResponse<String> get(String url) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).header("User-Agent", AGENT).GET().build();
		return HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

	private static String field(JsonObject json, String key) {
		JsonElement element = json.get(key);
		return element == null || element.isJsonNull() ? null : element.getAsString();
	}

	private static String firstArtist(String artist) {
		String trimmed = artist == null ? "" : artist.trim();
		int comma = trimmed.indexOf(", ");
		return comma > 0 ? trimmed.substring(0, comma) : trimmed;
	}

	private static String simplify(String value) {
		if (value == null) {
			return "";
		}
		return value.toLowerCase(java.util.Locale.ROOT).replaceAll("\\(.*?\\)|\\[.*?]", "").replaceAll("[^\\p{L}\\p{N}]", "");
	}

	private static String encode(String value) {
		return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
	}
}
