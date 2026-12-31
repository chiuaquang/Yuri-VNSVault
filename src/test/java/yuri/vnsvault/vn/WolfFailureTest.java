package yuri.vnsvault.vn;

import com.tyranor.runtime.wolf.WolfFailure;
import org.junit.Test;
import static org.junit.Assert.*;

public class WolfFailureTest {
    @Test public void nativeFailureKeepsOnlyNumericContext() {
        String context="stage=texture map=11 frame=10200 event=251 pc=786 op=210 pic=129";
        String line=WolfFailure.INSTANCE.report(new IllegalStateException("filesystem error: /private/game/secret.png"),"render",context);
        assertTrue(line.contains("ASSET_IO"));assertTrue(line.contains(context));
        assertFalse(line.contains("/private"));assertFalse(line.contains("secret.png"));
    }
    @Test public void unknownMessagesAndUntrustedContextDoNotLeak() {
        String line=WolfFailure.INSTANCE.report(new IllegalStateException("private dialogue/token"),"private stage","stage=texture file=/private/game");
        assertTrue(line.contains("ILLEGAL_STATE"));assertTrue(line.contains("unknown"));
        assertFalse(line.contains("private"));assertFalse(line.contains("dialogue"));
    }
    @Test public void categoriesDistinguishVmGraphicsAndAudio() {
        assertEquals("VM_BUDGET",WolfFailure.INSTANCE.code(new IllegalStateException("Parallel execution limit exceeded")));
        assertEquals("CAPTION_BITMAP",WolfFailure.INSTANCE.code(new IllegalStateException("Invalid caption bitmap")));
        assertEquals("SPRITE_BOUNDS",WolfFailure.INSTANCE.code(new IllegalStateException("Sprite outside image")));
        assertEquals("AUDIO_FORMAT",WolfFailure.INSTANCE.code(new IllegalStateException("Unsupported audio extension")));
        assertEquals("MEMORY",WolfFailure.INSTANCE.code(new OutOfMemoryError("private text")));
        assertEquals("NATIVE_JSON",WolfFailure.INSTANCE.code(new IllegalStateException("[json.exception.type_error.316] invalid UTF-8 byte")));
    }
}
