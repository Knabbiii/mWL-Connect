package de.knabbiii.mwlconnect.utils;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class AvatarUtilTest {

    @Test
    void testGetAvatarUrlWithUsername() {
        String url = AvatarUtil.getAvatarUrl("Notch");
        assertEquals("https://crafthead.net/avatar/Notch/128", url);
    }

    @Test
    void testGetAvatarUrlWithUuid() {
        UUID uuid = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
        String url = AvatarUtil.getAvatarUrl(uuid);
        assertEquals("https://crafthead.net/avatar/069a79f4-44e9-4726-a5be-fca90e38aaf5/128", url);
    }

    @Test
    void testGetAvatarUrlWithUuidString() {
        String url = AvatarUtil.getAvatarUrl("069a79f4-44e9-4726-a5be-fca90e38aaf5");
        assertEquals("https://crafthead.net/avatar/069a79f4-44e9-4726-a5be-fca90e38aaf5/128", url);
    }

    @Test
    void testGetAvatarUrlWithTrimmedUuidString() {
        String url = AvatarUtil.getAvatarUrl("069a79f444e94726a5befca90e38aaf5");
        assertEquals("https://crafthead.net/avatar/069a79f4-44e9-4726-a5be-fca90e38aaf5/128", url);
    }

    @Test
    void testGetAvatarUrlWithUsernameAndUuid() {
        UUID uuid = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
        String url = AvatarUtil.getAvatarUrl("Notch", uuid);
        assertEquals("https://crafthead.net/avatar/069a79f4-44e9-4726-a5be-fca90e38aaf5/128", url);
    }

    @Test
    void testGetAvatarUrlFallbackWhenNullOrBlank() {
        assertEquals("https://crafthead.net/avatar/MHF_Steve/128", AvatarUtil.getAvatarUrl((String) null));
        assertEquals("https://crafthead.net/avatar/MHF_Steve/128", AvatarUtil.getAvatarUrl(""));
        assertEquals("https://crafthead.net/avatar/MHF_Steve/128", AvatarUtil.getAvatarUrl((UUID) null));
    }

    @Test
    void testFormatUrlWithCustomPattern() {
        UUID uuid = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
        String pattern = "https://example.com/skins/{uuid}/{name}/{size}";
        String formatted = AvatarUtil.formatUrl(pattern, "Notch", uuid, 64);
        assertEquals("https://example.com/skins/069a79f4-44e9-4726-a5be-fca90e38aaf5/Notch/64", formatted);
    }

    @Test
    void testGetPatternForProvider() {
        assertEquals("https://crafthead.net/avatar/{identifier}/{size}", AvatarUtil.getPatternForProvider("crafthead"));
        assertEquals("https://crafatar.com/avatars/{identifier}?size={size}&overlay", AvatarUtil.getPatternForProvider("crafatar"));
        assertEquals("https://minotar.net/helm/{identifier}/{size}.png", AvatarUtil.getPatternForProvider("minotar"));
        assertEquals("https://mc-heads.net/avatar/{identifier}/{size}", AvatarUtil.getPatternForProvider("mc-heads"));
    }

    @Test
    void testParseUuid() {
        UUID expected = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
        assertEquals(expected, AvatarUtil.parseUuid("069a79f4-44e9-4726-a5be-fca90e38aaf5"));
        assertEquals(expected, AvatarUtil.parseUuid("069a79f444e94726a5befca90e38aaf5"));
        assertNull(AvatarUtil.parseUuid("Notch"));
        assertNull(AvatarUtil.parseUuid(null));
        assertNull(AvatarUtil.parseUuid("   "));
    }
}
