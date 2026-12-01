// --> Imports <--
import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;

import java.io.File;
import java.io.FileInputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Collections;

public class Sign {
	// --> Main <--
	public static void main(String[] Args) throws Exception {
		String KeystorePath = Args[0];
		String Alias = Args[1];
		String Pass = Args[2];
		File Input = new File(Args[3]);
		File Output = new File(Args[4]);
		KeyStore Store = KeyStore.getInstance(KeyStore.getDefaultType());

		try (FileInputStream Stream = new FileInputStream(KeystorePath)) {
			Store.load(Stream, Pass.toCharArray());
		}

		PrivateKey Key = (PrivateKey) Store.getKey(Alias, Pass.toCharArray());
		X509Certificate Cert = (X509Certificate) Store.getCertificate(Alias);
		ApkSigner.SignerConfig Config = new ApkSigner.SignerConfig.Builder("CERT", Key, Collections.singletonList(Cert)).build();
		new ApkSigner.Builder(Collections.singletonList(Config))
				.setInputApk(Input)
				.setOutputApk(Output)
				.setV1SigningEnabled(true)
				.setV2SigningEnabled(true)
				.setV3SigningEnabled(true)
				.setMinSdkVersion(26)
				.build()
				.sign();

		ApkVerifier.Result Check = new ApkVerifier.Builder(Output).build().verify();
		System.out.println("verified=" + Check.isVerified() + " v2=" + Check.isVerifiedUsingV2Scheme()
				+ " v3=" + Check.isVerifiedUsingV3Scheme());

		for (Object Problem : Check.getErrors()) {
			System.out.println("ERROR " + Problem);
		}

		if (!Check.isVerified()) System.exit(1);
	}
}
