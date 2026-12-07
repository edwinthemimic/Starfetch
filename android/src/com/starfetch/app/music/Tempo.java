package com.starfetch.app.music;

public final class Tempo {
	// --> Note: finds a song's BPM and where its beats fall, from how sharply the sound changes moment to moment

	// --> Config <--
	public static final int Rate = 11025;
	public static final int Longest = Rate * 360;
	static final int Window = 1024;
	static final int Hop = 128;
	static final double Slowest = 60;
	static final double Fastest = 200;

	// --> Types <--
	public static final class Beats {
		public double Bpm;
		public double PhaseMs;
		public double FrameMs;
		public double Strength;
		public float[] Envelope;
		public long LengthMs;
	}

	// --> Analysis <--
	public static Beats Analyze(float[] Samples, int Count) {
		Beats Result = new Beats();
		Result.FrameMs = Hop * 1000.0 / Rate;
		Result.LengthMs = Count * 1000L / Rate;
		Result.Envelope = Envelope(Samples, Count);
		float[] Onsets = Result.Envelope;
		double Fps = 1000.0 / Result.FrameMs;
		int Low = (int) Math.floor(60 * Fps / Fastest);
		int High = (int) Math.ceil(60 * Fps / Slowest);
		if (Onsets.length < High * 4) {
			Result.Bpm = 0;
			return Result;
		}

		double[] Similar = new double[High * 2 + 2];
		for (int Lag = 0; Lag < Similar.length; Lag++) Similar[Lag] = Correlate(Onsets, Lag);

		// --> Note: each candidate is scored by how well the beat repeats, leaning towards common tempos so half or double speed isn't picked by mistake
		int Best = Low;
		double BestScore = -1;
		for (int Lag = Low; Lag <= High; Lag++) {
			double Bpm = 60 * Fps / Lag;
			double Octaves = Math.log(Bpm / 120.0) / Math.log(2);
			double Lean = Math.exp(-0.5 * Octaves * Octaves / (0.85 * 0.85));
			double Score = (Similar[Lag] + 0.5 * Similar[Math.min(Similar.length - 1, Lag * 2)]) * Lean;
			if (Score > BestScore) {
				BestScore = Score;
				Best = Lag;
			}
		}

		double Period = Best;
		if (Best > Low && Best < High) {
			double Before = Similar[Best - 1];
			double Here = Similar[Best];
			double After = Similar[Best + 1];
			double Bend = Before - 2 * Here + After;
			if (Bend < 0) Period = Best + 0.5 * (Before - After) / Bend;
		}

		Result.Bpm = 60 * Fps / Period;
		Result.Strength = Similar[0] > 0 ? Math.max(0, Math.min(1, Similar[Best] / Similar[0])) : 0;
		Result.PhaseMs = Phase(Onsets, Period) * Result.FrameMs;
		return Result;
	}

	static float[] Envelope(float[] Samples, int Count) {
		// --> Note: spectral flux: how much louder each pitch band got since the last moment, added up; beats show as spikes
		int Frames = Math.max(0, (Count - Window) / Hop + 1);
		float[] Flux = new float[Frames];
		float[] Real = new float[Window];
		float[] Imag = new float[Window];
		float[] Shape = new float[Window];
		for (int Index = 0; Index < Window; Index++) Shape[Index] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * Index / Window));
		float[] Last = new float[Window / 2];
		for (int Frame = 0; Frame < Frames; Frame++) {
			int Start = Frame * Hop;
			for (int Index = 0; Index < Window; Index++) {
				Real[Index] = Samples[Start + Index] * Shape[Index];
				Imag[Index] = 0;
			}

			Fft(Real, Imag);
			float Rise = 0;
			for (int Bin = 1; Bin < Window / 2; Bin++) {
				float Level = (float) Math.log1p(10 * Math.sqrt(Real[Bin] * Real[Bin] + Imag[Bin] * Imag[Bin]));
				if (Frame > 0 && Level > Last[Bin]) Rise += Level - Last[Bin];
				Last[Bin] = Level;
			}

			Flux[Frame] = Rise;
		}

		// --> Note: the local average is taken away so only real jumps count, then everything is scaled to 0..1
		float[] Clean = new float[Frames];
		int Reach = 16;
		double Sum = 0;
		for (int Index = 0; Index < Math.min(Frames, Reach); Index++) Sum += Flux[Index];
		float Most = 0;
		for (int Frame = 0; Frame < Frames; Frame++) {
			if (Frame + Reach < Frames) Sum += Flux[Frame + Reach];
			if (Frame - Reach - 1 >= 0) Sum -= Flux[Frame - Reach - 1];
			int Span = Math.min(Frames - 1, Frame + Reach) - Math.max(0, Frame - Reach) + 1;
			Clean[Frame] = (float) Math.max(0, Flux[Frame] - Sum / Span);
			Most = Math.max(Most, Clean[Frame]);
		}

		if (Most > 0) {
			for (int Frame = 0; Frame < Frames; Frame++) Clean[Frame] /= Most;
		}

		return Clean;
	}

	static double Correlate(float[] Onsets, int Lag) {
		double Total = 0;
		int Pairs = Onsets.length - Lag;
		if (Pairs <= 0) return 0;

		for (int Index = 0; Index < Pairs; Index++) Total += Onsets[Index] * Onsets[Index + Lag];
		return Total / Pairs;
	}

	static double Phase(float[] Onsets, double Period) {
		// --> Note: slides a comb of beats across the song and keeps the offset that lands on the most spikes
		double Best = 0;
		double BestScore = -1;
		for (double Offset = 0; Offset < Period; Offset += 0.5) {
			double Score = 0;
			for (double At = Offset; At < Onsets.length - 1; At += Period) Score += Sample(Onsets, At);
			if (Score > BestScore) {
				BestScore = Score;
				Best = Offset;
			}
		}

		return Best;
	}

	static double Sample(float[] Onsets, double At) {
		int Whole = (int) At;
		if (Whole < 0 || Whole >= Onsets.length - 1) return 0;

		double Part = At - Whole;
		return Onsets[Whole] * (1 - Part) + Onsets[Whole + 1] * Part;
	}

	// --> Matching two songs <--
	public static double Stretch(double BeatBpm, double VocalBpm) {
		// --> Note: how much faster the vocals play so they hit the instrumental's tempo; half or double time is used when that's a smaller change
		if (BeatBpm <= 0 || VocalBpm <= 0) return 1;

		double Ratio = BeatBpm / VocalBpm;
		while (Ratio > Math.sqrt(2)) Ratio /= 2;
		while (Ratio < 1 / Math.sqrt(2)) Ratio *= 2;
		return Ratio;
	}

	public static double Delay(Beats Beat, Beats Vocal, double Ratio) {
		// --> Note: how long to hold the vocals back so their beats land on the instrumental's, trying every half beat of a bar and keeping the best fit
		// --> Note: half beats matter when one song is in half time (a 140 BPM song over an 87 BPM beat)
		if (Beat.Bpm <= 0 || Vocal.Bpm <= 0) return 0;

		double Period = 60000.0 / Beat.Bpm;
		double Start = ((Beat.PhaseMs - Vocal.PhaseMs / Ratio) % Period + Period) % Period;
		double Best = Start;
		double BestScore = -1;
		for (int Shift = 0; Shift < 8; Shift++) {
			double Hold = Start + Shift * Period / 2;
			double Score = 0;
			for (int Frame = 0; Frame < Beat.Envelope.length; Frame++) {
				double Later = Frame * Beat.FrameMs - Hold;
				if (Later < 0) continue;

				double Source = Later * Ratio / Vocal.FrameMs;
				if (Source >= Vocal.Envelope.length - 1) break;

				Score += Beat.Envelope[Frame] * Sample(Vocal.Envelope, Source);
			}

			if (Score > BestScore) {
				BestScore = Score;
				Best = Hold;
			}
		}

		return Best;
	}

	// --> The ffmpeg recipes <--
	public static String StemGraph(double Ratio, double HoldMs, long BeatLengthMs) {
		// --> Note: input 0 is the instrumental and input 1 the vocals, already separated by the AI model; the vocals are stretched, held back and laid on top
		String Stretch = Math.abs(Ratio - 1) < 0.004 ? "" : String.format(java.util.Locale.ROOT, "rubberband=tempo=%.5f:pitchq=quality,", Ratio);
		String Fade = BeatLengthMs > 20000 ? String.format(java.util.Locale.ROOT, ",afade=t=out:st=%.2f:d=4", BeatLengthMs / 1000.0 - 4.5) : "";
		return "[0:a:0]aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo[inst];"
				+ "[1:a:0]aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo," + Stretch
				+ String.format(java.util.Locale.ROOT, "adelay=delays=%d:all=1[voc];", Math.max(0, Math.round(HoldMs)))
				+ "[inst][voc]amix=inputs=2:duration=first:normalize=0,alimiter=limit=0.9:level=false" + Fade + "[out]";
	}

	// --> Note: the fallback when the AI separator can't run: the centre of a song (where vocals usually sit) is pulled out with ffmpeg's surround upmix
	public static String Graph(double Ratio, double HoldMs, long BeatLengthMs) {
		// --> Note: input 0 gives the instrumental, input 1 the vocals. The centre of a song (where vocals sit) is pulled out with ffmpeg's surround upmix;
		// --> Note: the instrumental is the song minus that centre (its bass is kept), the vocals are that centre with the lows and highs trimmed
		// --> Note: the upmix runs 2048 samples late, so the song is held back to match and both are trimmed back into time
		String Stretch = Math.abs(Ratio - 1) < 0.004 ? "" : String.format(java.util.Locale.ROOT, "rubberband=tempo=%.5f:pitchq=quality,", Ratio);
		String Fade = BeatLengthMs > 20000 ? String.format(java.util.Locale.ROOT, ",afade=t=out:st=%.2f:d=4", BeatLengthMs / 1000.0 - 4.5) : "";
		return "[0:a:0]aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,asplit=2[song][centre];"
				+ "[centre]surround=chl_out=3.0,pan=mono|c0=FC,asplit=2[voice][low];"
				+ "[low]lowpass=f=150,lowpass=f=150[bass];"
				+ "[song]adelay=delays=2048S:all=1[held];"
				+ "[held][voice][bass]amerge=inputs=3,pan=stereo|c0=c0-1.41*c2+1.41*c3|c1=c1-1.41*c2+1.41*c3,"
				+ "atrim=start_sample=2048,asetpts=PTS-STARTPTS,dynaudnorm=f=400:g=21:p=0.7[inst];"
				+ "[1:a:0]aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,surround=chl_out=3.0,pan=mono|c0=FC,"
				+ "atrim=start_sample=2048,asetpts=PTS-STARTPTS,highpass=f=140,highpass=f=140,lowpass=f=9500," + Stretch
				+ String.format(java.util.Locale.ROOT, "adelay=delays=%d:all=1,", Math.max(0, Math.round(HoldMs)))
				+ "dynaudnorm=f=400:g=21:p=0.7,pan=stereo|c0=c0|c1=c0[voc];"
				+ "[inst][voc]amix=inputs=2:duration=first:normalize=0,alimiter=limit=0.9:level=false" + Fade + "[out]";
	}

	// --> FFT <--
	static void Fft(float[] Real, float[] Imag) {
		int Size = Real.length;
		for (int Index = 1, Flip = 0; Index < Size; Index++) {
			int Bit = Size >> 1;
			for (; (Flip & Bit) != 0; Bit >>= 1) Flip ^= Bit;
			Flip ^= Bit;
			if (Index < Flip) {
				float Keep = Real[Index];
				Real[Index] = Real[Flip];
				Real[Flip] = Keep;
				Keep = Imag[Index];
				Imag[Index] = Imag[Flip];
				Imag[Flip] = Keep;
			}
		}

		for (int Length = 2; Length <= Size; Length <<= 1) {
			double Angle = -2 * Math.PI / Length;
			float StepReal = (float) Math.cos(Angle);
			float StepImag = (float) Math.sin(Angle);
			for (int Start = 0; Start < Size; Start += Length) {
				float TurnReal = 1;
				float TurnImag = 0;
				for (int Index = 0; Index < Length / 2; Index++) {
					int A = Start + Index;
					int B = A + Length / 2;
					float BReal = Real[B] * TurnReal - Imag[B] * TurnImag;
					float BImag = Real[B] * TurnImag + Imag[B] * TurnReal;
					Real[B] = Real[A] - BReal;
					Imag[B] = Imag[A] - BImag;
					Real[A] += BReal;
					Imag[A] += BImag;
					float Next = TurnReal * StepReal - TurnImag * StepImag;
					TurnImag = TurnReal * StepImag + TurnImag * StepReal;
					TurnReal = Next;
				}
			}
		}
	}
}
