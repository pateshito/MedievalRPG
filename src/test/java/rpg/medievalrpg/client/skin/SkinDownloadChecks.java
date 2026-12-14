package rpg.medievalrpg.client.skin;

import rpg.medievalrpg.npc.VillagerSkinSettings;

import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.util.List;

public final class SkinDownloadChecks {
    private SkinDownloadChecks() {}

    public static void check() throws Exception {
        for (String ip : List.of("127.0.0.1", "169.254.169.254", "10.0.0.1", "172.16.0.1",
                "192.168.0.1", "100.64.0.1", "192.0.2.1", "198.18.0.1", "::1", "fc00::1", "fe80::1")) {
            if (SkinDownload.publicAddress(InetAddress.getByName(ip))) {
                throw new AssertionError("Restricted skin destination accepted: " + ip);
            }
        }
        for (String url : List.of("file:///tmp/skin", "http://example.org/skin", "https://a@example.org/skin",
                "https://example.org:8443/skin", "https://localhost/skin")) {
            try {
                VillagerSkinSettings.validateUrl(url);
                throw new AssertionError("Invalid skin URL accepted: " + url);
            } catch (IllegalArgumentException expected) {
                // Rejected before any connection.
            }
        }
        VillagerSkinSettings.validateUrl("https://images.example.org/without-extension");
        var png = ByteBuffer.allocate(33);
        png.putLong(0x89504e470d0a1a0aL).putInt(13).putInt(0x49484452).putInt(64).putInt(32);
        if (!SkinDownload.validPngHeader(png.array())) {
            throw new AssertionError("Legacy skin dimensions incorrectly rejected");
        }
        png.putInt(16, 1024);
        if (SkinDownload.validPngHeader(png.array())) {
            throw new AssertionError("Oversized skin accepted");
        }
    }
}
