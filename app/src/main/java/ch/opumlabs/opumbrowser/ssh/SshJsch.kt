package ch.opumlabs.opumbrowser.ssh

import com.jcraft.jsch.JSch

/**
 * JSch set up for Android (2026-12-06). JSch picks its Ed25519, Curve25519 and ML-KEM classes by Java version from a
 * multi-release jar, which Android does not read; the Java 15 versions it would then guess need crypto Android does not
 * have. So the Bouncy Castle versions are named here, once, before the first connection.
 */
object SshJsch {
    @Volatile private var ready = false

    /** A new [JSch] with the Android-safe algorithm classes in place. */
    fun create(): JSch {
        if (!ready) {
            synchronized(this) {
                if (!ready) {
                    JSch.setConfig(BC_CLASSES)
                    ready = true
                }
            }
        }
        return JSch()
    }

    private val BC_CLASSES = java.util.Hashtable(
        mapOf(
            "xdh" to "com.jcraft.jsch.bc.XDH",
            "keypairgen.eddsa" to "com.jcraft.jsch.bc.KeyPairGenEdDSA",
            "keypairgen_fromprivate.eddsa" to "com.jcraft.jsch.bc.KeyPairGenEdDSA",
            "ssh-ed25519" to "com.jcraft.jsch.bc.SignatureEd25519",
            "ssh-ed448" to "com.jcraft.jsch.bc.SignatureEd448",
            "chacha20-poly1305@openssh.com" to "com.jcraft.jsch.bc.ChaCha20Poly1305",
            "mlkem768" to "com.jcraft.jsch.bc.MLKEM768",
            "mlkem1024" to "com.jcraft.jsch.bc.MLKEM1024",
            "sntrup761" to "com.jcraft.jsch.bc.SNTRUP761",
        ),
    )
}
