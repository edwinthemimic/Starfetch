package com.starfetch.app.music;

// --> Imports <--
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class SyncClient {
	// --> Note: the phone's side of talking to Starfetch Music on the PC. No Android classes here, so it can be tested on its own.
	// --> Note: It speaks plain HTTP over a socket on your own Wi-Fi (Android's web settings only allow https or this phone itself)

	// --> Config <--
	public static final int FindPort = 47391;
	public static final int Port = 47392;
	static final byte[] Hello = "STARFETCH-MUSIC?".getBytes(StandardCharsets.US_ASCII);
	static final int Head = 256 * 1024;
	static final int Tail = 64 * 1024;

	// --> Types <--
	public static final class Pc {
		public String Name;
		public String Id;
		public String Host;
		public int Port;
	}

	public static final class Answer {
		public int Code;
		public byte[] Body = new byte[0];

		public JSONObject Json() throws Exception {
			return new JSONObject(new String(Body, StandardCharsets.UTF_8));
		}

		public String Problem() {
			try {
				return Json().optString("Error", "The PC answered " + Code);
			} catch (Exception Error) {
				return "The PC answered " + Code;
			}
		}
	}

	public interface Moved {
		void Bytes(long Done);
	}

	// --> Finding the PC <--
	public static List<Pc> Find(int WaitMs) {
		// --> Note: shouts a hello to every device on the Wi-Fi; each Starfetch PC answers with its name
		List<Pc> Found = new ArrayList<>();
		Set<String> Seen = new HashSet<>();
		try (DatagramSocket Shout = new DatagramSocket()) {
			Shout.setBroadcast(true);
			Shout.setSoTimeout(250);
			for (InetAddress Target : Broadcasts()) {
				try {
					Shout.send(new DatagramPacket(Hello, Hello.length, Target, FindPort));
				} catch (IOException Skip) {
					// --> Note: some networks refuse one kind of broadcast; the others still go out
				}
			}

			long Until = System.currentTimeMillis() + WaitMs;
			byte[] Buffer = new byte[1024];
			while (System.currentTimeMillis() < Until) {
				DatagramPacket Reply = new DatagramPacket(Buffer, Buffer.length);
				try {
					Shout.receive(Reply);
				} catch (java.net.SocketTimeoutException Again) {
					continue;
				}

				try {
					JSONObject Info = new JSONObject(new String(Reply.getData(), 0, Reply.getLength(), StandardCharsets.UTF_8));
					Pc Item = new Pc();
					Item.Name = Info.optString("Name", "PC");
					Item.Id = Info.optString("Id", "");
					Item.Port = Info.optInt("Port", Port);
					Item.Host = Reply.getAddress().getHostAddress();
					if (Seen.add(Item.Id + "@" + Item.Host)) Found.add(Item);
				} catch (Exception Skip) {
					// --> Note: not a Starfetch answer
				}
			}
		} catch (IOException Error) {
			// --> Note: no network; nothing found
		}

		return Found;
	}

	static List<InetAddress> Broadcasts() {
		List<InetAddress> Out = new ArrayList<>();
		try {
			Out.add(InetAddress.getByName("255.255.255.255"));
			Enumeration<NetworkInterface> Cards = NetworkInterface.getNetworkInterfaces();
			while (Cards != null && Cards.hasMoreElements()) {
				NetworkInterface Card = Cards.nextElement();
				if (!Card.isUp() || Card.isLoopback()) continue;

				for (InterfaceAddress Address : Card.getInterfaceAddresses()) {
					if (Address.getBroadcast() != null) Out.add(Address.getBroadcast());
				}
			}
		} catch (Exception Error) {
			// --> Note: the plain broadcast is still there
		}

		return Out;
	}

	// --> A small HTTP client <--
	public static Answer Send(String Host, int Port, String Method, String Path, String Token, byte[] Body, InputStream Upload, long UploadSize, OutputStream Download, Moved Progress) throws IOException {
		try (Socket Link = new Socket()) {
			Link.connect(new InetSocketAddress(Host, Port), 6000);
			Link.setSoTimeout(120000);
			OutputStream Out = Link.getOutputStream();
			long Length = Body != null ? Body.length : Upload != null ? UploadSize : 0;
			StringBuilder Top = new StringBuilder();
			Top.append(Method).append(' ').append(Path).append(" HTTP/1.1\r\n");
			Top.append("Host: ").append(Host).append(':').append(Port).append("\r\n");
			Top.append("Connection: close\r\n");
			if (Token != null) Top.append("X-Token: ").append(Token).append("\r\n");
			Top.append("Content-Type: ").append(Body != null ? "application/json" : "application/octet-stream").append("\r\n");
			Top.append("Content-Length: ").append(Length).append("\r\n\r\n");
			Out.write(Top.toString().getBytes(StandardCharsets.UTF_8));
			if (Body != null) Out.write(Body);
			if (Upload != null) Copy(Upload, Out, UploadSize, Progress);
			Out.flush();

			InputStream In = new java.io.BufferedInputStream(Link.getInputStream(), 1 << 16);
			String Status = Line(In);
			String[] Parts = Status.split(" ");
			if (Parts.length < 2) throw new IOException("The PC sent something unexpected");

			Answer Result = new Answer();
			Result.Code = Integer.parseInt(Parts[1]);
			long Size = -1;
			String Header;
			while (!(Header = Line(In)).isEmpty()) {
				int Colon = Header.indexOf(':');
				if (Colon > 0 && Header.substring(0, Colon).trim().equalsIgnoreCase("Content-Length")) Size = Long.parseLong(Header.substring(Colon + 1).trim());
			}

			if (Download != null && Result.Code == 200) {
				Copy(In, Download, Size, Progress);
			} else {
				ByteArrayOutputStream Kept = new ByteArrayOutputStream();
				Copy(In, Kept, Size, null);
				Result.Body = Kept.toByteArray();
			}

			return Result;
		}
	}

	public static Answer Json(String Host, int Port, String Path, String Token, JSONObject Body) throws IOException {
		return Send(Host, Port, Body == null ? "GET" : "POST", Path, Token, Body == null ? null : Body.toString().getBytes(StandardCharsets.UTF_8), null, 0, null, null);
	}

	static String Line(InputStream In) throws IOException {
		ByteArrayOutputStream Kept = new ByteArrayOutputStream();
		int Next;
		while ((Next = In.read()) >= 0) {
			if (Next == '\n') break;
			if (Next != '\r') Kept.write(Next);
		}

		if (Next < 0 && Kept.size() == 0) throw new IOException("The PC closed the connection");

		return new String(Kept.toByteArray(), StandardCharsets.UTF_8);
	}

	static void Copy(InputStream In, OutputStream Out, long Size, Moved Progress) throws IOException {
		byte[] Buffer = new byte[1 << 16];
		long Done = 0;
		while (Size < 0 || Done < Size) {
			int Want = Size < 0 ? Buffer.length : (int) Math.min(Buffer.length, Size - Done);
			int Count = In.read(Buffer, 0, Want);
			if (Count < 0) break;

			Out.write(Buffer, 0, Count);
			Done += Count;
			if (Progress != null) Progress.Bytes(Done);
		}

		if (Size >= 0 && Done < Size) throw new IOException("The connection to the PC dropped");
	}

	// --> Fingerprints <--
	public static String Fingerprint(FileChannel Source, long Size) throws Exception {
		// --> Note: the same recipe as the PC (size, first 256 KB, last 64 KB), so a copied song matches on both sides
		MessageDigest Digest = MessageDigest.getInstance("SHA-256");
		Digest.update((Size + ":").getBytes(StandardCharsets.US_ASCII));
		Digest.update(Read(Source, 0, (int) Math.min(Head, Size)));
		if (Size > Head) {
			long From = Math.max(Head, Size - Tail);
			Digest.update(Read(Source, From, (int) (Size - From)));
		}

		return Hex(Digest.digest()).substring(0, 32);
	}

	static byte[] Read(FileChannel Source, long From, int Count) throws IOException {
		ByteBuffer Buffer = ByteBuffer.allocate(Count);
		while (Buffer.hasRemaining()) {
			int Got = Source.read(Buffer, From + Buffer.position());
			if (Got < 0) break;
		}

		return Buffer.array();
	}

	public static String Sha256(InputStream In) throws Exception {
		MessageDigest Digest = MessageDigest.getInstance("SHA-256");
		byte[] Buffer = new byte[1 << 16];
		int Count;
		while ((Count = In.read(Buffer)) > 0) Digest.update(Buffer, 0, Count);
		return Hex(Digest.digest());
	}

	static String Hex(byte[] Data) {
		StringBuilder Text = new StringBuilder();
		for (byte Part : Data) Text.append(String.format(Locale.ROOT, "%02x", Part));
		return Text.toString();
	}

	// --> The shared lists ("book") <--
	public static List<String> Strings(JSONArray Source) {
		List<String> Out = new ArrayList<>();
		for (int Index = 0; Source != null && Index < Source.length(); Index++) Out.add(Source.optString(Index));
		return Out;
	}

	public static JSONObject Carry(JSONObject Fresh, JSONObject Base, Set<String> Present) throws Exception {
		// --> Note: songs this phone doesn't have still belong in its lists, so they're carried over from the last agreed state (same rule as the PC)
		if (Base == null) return Fresh;

		JSONObject Out = new JSONObject();
		for (String Key : new String[] { "Liked", "Hidden" }) {
			LinkedHashSet<String> Items = new LinkedHashSet<>(Strings(Fresh.optJSONArray(Key)));
			for (String Fp : Strings(Base.optJSONArray(Key))) {
				if (!Present.contains(Fp)) Items.add(Fp);
			}

			Out.put(Key, new JSONArray(new ArrayList<>(Items)));
		}

		JSONArray Lists = new JSONArray();
		JSONArray Given = Fresh.optJSONArray("Playlists");
		for (int Index = 0; Given != null && Index < Given.length(); Index++) {
			JSONObject Item = Given.getJSONObject(Index);
			List<String> Songs = Strings(Item.optJSONArray("Songs"));
			JSONObject Before = FindList(Base.optJSONArray("Playlists"), Item.getString("Id"));
			List<String> Old = Before == null ? Collections.<String>emptyList() : Strings(Before.optJSONArray("Songs"));
			for (int Step = 0; Step < Old.size(); Step++) {
				String Fp = Old.get(Step);
				if (!Present.contains(Fp) && !Songs.contains(Fp)) Songs.add(Math.min(Step, Songs.size()), Fp);
			}

			Lists.put(new JSONObject().put("Id", Item.getString("Id")).put("Name", Item.getString("Name")).put("Songs", new JSONArray(Songs)));
		}

		Out.put("Playlists", Lists);
		JSONObject Edits = new JSONObject(Fresh.optJSONObject("Edits") == null ? "{}" : Fresh.getJSONObject("Edits").toString());
		JSONObject OldEdits = Base.optJSONObject("Edits");
		if (OldEdits != null) {
			Iterator<String> Keys = OldEdits.keys();
			while (Keys.hasNext()) {
				String Fp = Keys.next();
				if (!Present.contains(Fp) && !Edits.has(Fp)) Edits.put(Fp, OldEdits.get(Fp));
			}
		}

		Out.put("Edits", Edits);
		Out.put("AllSongs", Fresh.optBoolean("AllSongs", true));
		return Out;
	}

	static JSONObject FindList(JSONArray Lists, String Id) throws Exception {
		for (int Index = 0; Lists != null && Index < Lists.length(); Index++) {
			if (Lists.getJSONObject(Index).optString("Id").equals(Id)) return Lists.getJSONObject(Index);
		}

		return null;
	}
}
