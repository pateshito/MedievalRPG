package rpg.medievalrpg.client.skin;

import rpg.medievalrpg.npc.VillagerSkinSettings;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class SkinDownload {
    static final int MAX_BYTES = 65_536;

    private SkinDownload() {}

    static byte[] fetch(String source) throws IOException {
        var url = VillagerSkinSettings.validateUrl(source);
        String host = url.getHost();
        var addresses = InetAddress.getAllByName(host);
        if (addresses.length == 0 || Arrays.stream(addresses).anyMatch(address -> !publicAddress(address))) {
            throw new IOException("Skin host resolved to a restricted address");
        }
        var address = Arrays.stream(addresses).filter(Inet4Address.class::isInstance).findFirst()
                .orElseThrow(() -> new IOException("Skin host has no public IPv4 address"));
        try (var transport = new Socket()) {
            transport.connect(new InetSocketAddress(address, 443), 3000);
            transport.setSoTimeout(2500);
            try (var tls = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                    .createSocket(transport, host, 443, true)) {
                var parameters = tls.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                tls.setSSLParameters(parameters);
                tls.startHandshake();
                String target = url.getRawPath().isEmpty() ? "/" : url.getRawPath();
                if (url.getRawQuery() != null) {
                    target += "?" + url.getRawQuery();
                }
                String request = "GET " + target + " HTTP/1.0\r\nHost: " + host
                        + "\r\nAccept: image/png\r\nConnection: close\r\n\r\n";
                tls.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
                try (var input = new BufferedInputStream(tls.getInputStream())) {
                    return readResponse(input);
                }
            }
        }
    }

    private static byte[] readResponse(BufferedInputStream input) throws IOException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        String status = line(input, deadline);
        if (!status.matches("HTTP/1\\.[01] 200(?: .*)?")) {
            throw new IOException("Skin endpoint did not return a direct success response");
        }
        int length = -1;
        for (int i = 0; i < 48; i++) {
            String header = line(input, deadline);
            if (header.isEmpty()) {
                var body = new ByteArrayOutputStream();
                byte[] buffer = new byte[2048];
                int bytes;
                while (length < 0 || body.size() < length) {
                    if (System.nanoTime() > deadline) {
                        throw new IOException("Skin download timed out");
                    }
                    int limit = length < 0 ? buffer.length : Math.min(buffer.length, length - body.size());
                    bytes = input.read(buffer, 0, limit);
                    if (bytes < 0) {
                        break;
                    }
                    if (body.size() + bytes > MAX_BYTES) {
                        throw new IOException("Skin image is too large");
                    }
                    body.write(buffer, 0, bytes);
                }
                if (length >= 0 && body.size() != length) {
                    throw new IOException("Incomplete skin response");
                }
                byte[] image = body.toByteArray();
                if (!validPngHeader(image)) {
                    throw new IOException("Skin must be a PNG measuring 64 × 64 or 64 × 32");
                }
                return image;
            }
            int colon = header.indexOf(':');
            if (colon < 1) {
                throw new IOException("Malformed skin response");
            }
            String key = header.substring(0, colon);
            if (key.equalsIgnoreCase("Content-Length")) {
                String value = header.substring(colon + 1).strip();
                if (length != -1 || !value.matches("[0-9]{1,5}")) {
                    throw new IOException("Invalid skin content length");
                }
                length = Integer.parseInt(value);
                if (length > MAX_BYTES) {
                    throw new IOException("Skin image is too large");
                }
            } else if (key.equalsIgnoreCase("Transfer-Encoding") || key.equalsIgnoreCase("Content-Encoding")) {
                throw new IOException("Unsupported skin response encoding");
            }
        }
        throw new IOException("Too many response headers");
    }

    private static String line(BufferedInputStream input, long deadline) throws IOException {
        var result = new ByteArrayOutputStream();
        while (result.size() < 2048 && System.nanoTime() <= deadline) {
            int value = input.read();
            if (value < 0) {
                break;
            }
            if (value == '\r') {
                if (input.read() == '\n') {
                    return result.toString(StandardCharsets.US_ASCII);
                }
                break;
            }
            if (value < 32 && value != '\t' || value > 126) {
                break;
            }
            result.write(value);
        }
        throw new IOException("Invalid response line");
    }

    static boolean validPngHeader(byte[] data) {
        if (data.length < 33 || data.length > MAX_BYTES) {
            return false;
        }
        var header = ByteBuffer.wrap(data);
        if (header.getLong() != 0x89504e470d0a1a0aL || header.getInt() != 13 || header.getInt() != 0x49484452) {
            return false;
        }
        int width = header.getInt();
        int height = header.getInt();
        return width == 64 && (height == 32 || height == 64);
    }

    static boolean publicAddress(InetAddress address) {
        if (!(address instanceof Inet4Address ipv4)) {
            // Only globally routed IPv6 unicast is allowed in the DNS answer. Connections are pinned to IPv4.
            byte[] bytes = address.getAddress();
            return (bytes[0] & 0xE0) == 0x20 && !address.isSiteLocalAddress()
                    && !(bytes[0] == 0x20 && bytes[1] == 1 && bytes[2] == 0x0d && bytes[3] == (byte) 0xb8);
        }
        byte[] bytes = ipv4.getAddress();
        int a = Byte.toUnsignedInt(bytes[0]);
        int b = Byte.toUnsignedInt(bytes[1]);
        int c = Byte.toUnsignedInt(bytes[2]);
        return a != 0 && a != 10 && a != 127 && a < 224
                && !(a == 100 && b >= 64 && b < 128)
                && !(a == 169 && b == 254) && !(a == 172 && b >= 16 && b < 32)
                && !(a == 192 && (b == 168 || b == 0 && (c == 0 || c == 2) || b == 88 && c == 99))
                && !(a == 198 && (b == 18 || b == 19 || b == 51 && c == 100))
                && !(a == 203 && b == 0 && c == 113);
    }
}
