package tech.api.spotify.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import tech.api.spotify.Cliente.Album;
import tech.api.spotify.Cliente.AuthSpotifyClient;
import tech.api.spotify.Cliente.LoginRequest;
import tech.api.spotify.Cliente.AlbumSpotifyClient;

import java.util.List;

@RestController
@RequestMapping("/spotify/api")
public class AlbumController {

    private final AuthSpotifyClient authSpotifyClient;
    private final AlbumSpotifyClient albumSpotifyClient;
    private final String spotifyClientId;
    private final String spotifyClientSecret;

    public AlbumController(AuthSpotifyClient authSpotifyClient,
            AlbumSpotifyClient albumSpotifyClient,
            @Value("${SPOTIFY_CLIENT_ID}") String spotifyClientId,
            @Value("${SPOTIFY_CLIENT_SECRET}") String spotifyClientSecret) {
        this.authSpotifyClient = authSpotifyClient;
        this.albumSpotifyClient = albumSpotifyClient;
        this.spotifyClientId = spotifyClientId;
        this.spotifyClientSecret = spotifyClientSecret;
    }

    @GetMapping("/albums")
    public ResponseEntity<List<Album>> helloWorld() {

        var request = new LoginRequest(
                "client_credentials",
                spotifyClientId,
                spotifyClientSecret);
        var token = authSpotifyClient.login(request).getAccessToken();

        var response = albumSpotifyClient.getReleases("Bearer " + token);

        return ResponseEntity.ok(response.getAlbums().getItems());
    }
}