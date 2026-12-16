package com.starfetch.app.music;

// --> Imports <--
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.starfetch.app.R;

public final class Look {
	// --> Colors <--
	// --> Note: these follow the chosen theme, so they're set when the music screen opens rather than fixed
	public static int Bg = 0xFF0B0C10;
	public static int Surface = 0xFF16181F;
	public static int Raised = 0xFF1F222B;
	public static int Line = 0xFF2E323D;
	public static int Muted = 0xFF9AA1B2;
	public static int Faint = 0xFF6B7385;
	public static int Accent = 0xFF8FB4FF;
	public static final int Danger = 0xFFFF7A85;
	public static final int Good = 0xFF6FE3A1;
	public static final int[] Brand = { 0xFF5AD1FF, 0xFF8F6BFF };
	public static final int[] LikedColors = { 0xFF4A2BD6, 0xFF8FD3FF };

	// --> Themes (the same set as Starfetch Music on the PC) <--
	public static final String[] ThemeNames = { "Midnight", "Nova", "Ocean", "Forest", "Sunset", "Rose", "Black" };
	// --> Note: per theme: background, surface, raised, line, muted text, faint text, accent
	static final int[][] ThemeColors = {
			{ 0xFF0B0C10, 0xFF16181F, 0xFF1F222B, 0xFF2E323D, 0xFF9AA1B2, 0xFF6B7385, 0xFF8FB4FF },
			{ 0xFF0E0A16, 0xFF1A1426, 0xFF251D35, 0xFF362B4B, 0xFFA99CC2, 0xFF76698F, 0xFFC29BFF },
			{ 0xFF07121A, 0xFF0F1F2A, 0xFF172B38, 0xFF22394A, 0xFF93AFC2, 0xFF5F7D90, 0xFF4FD1E8 },
			{ 0xFF0A120D, 0xFF132018, 0xFF1B2C21, 0xFF283D2F, 0xFF9DB8A5, 0xFF6A8472, 0xFF7EE08A },
			{ 0xFF140C0A, 0xFF221613, 0xFF2E1E1A, 0xFF412A24, 0xFFC2A69C, 0xFF8F7269, 0xFFFFA066 },
			{ 0xFF140A10, 0xFF22131C, 0xFF2E1A26, 0xFF432636, 0xFFC6A0B4, 0xFF917080, 0xFFFF7FB3 },
			{ 0xFF000000, 0xFF0B0B0D, 0xFF161619, 0xFF26262C, 0xFF9A9AA6, 0xFF66666F, 0xFFE6E6EA },
	};
	public static String Theme = "Midnight";

	public static void UseTheme(Context Where) {
		Apply(Where.getSharedPreferences("look", Context.MODE_PRIVATE).getString("Theme", "Midnight"));
	}

	public static void SetTheme(Context Where, String Name) {
		Where.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("Theme", Name).apply();
		Apply(Name);
	}

	public static int[] ThemeOf(String Name) {
		for (int Index = 0; Index < ThemeNames.length; Index++) {
			if (ThemeNames[Index].equals(Name)) return ThemeColors[Index];
		}

		return ThemeColors[0];
	}

	static void Apply(String Name) {
		int[] Colors = ThemeOf(Name);
		Theme = Colors == ThemeColors[0] && !"Midnight".equals(Name) ? "Midnight" : Name;
		Bg = Colors[0];
		Surface = Colors[1];
		Raised = Colors[2];
		Line = Colors[3];
		Muted = Colors[4];
		Faint = Colors[5];
		Accent = Colors[6];
	}

	// --> Motion <--
	// --> Note: the same easing curves Android's own Material motion uses: quick to start, long gentle landing
	public static final android.view.animation.Interpolator Ease = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
	public static final android.view.animation.Interpolator EaseOut = new android.view.animation.PathInterpolator(0.3f, 0f, 0.8f, 0.15f);
	public static final android.view.animation.Interpolator Spring = new android.view.animation.OvershootInterpolator(1.1f);

	// --> State <--
	private static final SparseArray<Typeface> Fonts = new SparseArray<>();

	// --> Fonts <--
	public static Typeface Font(Context Where, int Weight) {
		// --> Note: Inter, bundled with the app; every weight comes from one variable font file
		Typeface Found = Fonts.get(Weight);
		if (Found != null) return Found;

		try {
			Found = new Typeface.Builder(Where.getAssets(), "fonts/Inter.ttf").setFontVariationSettings("'wght' " + Weight).build();
		} catch (Exception Error) {
			Found = null;
		}

		if (Found == null) Found = Typeface.create("sans-serif", Weight >= 600 ? Typeface.BOLD : Typeface.NORMAL);
		Fonts.put(Weight, Found);
		return Found;
	}

	// --> Sizes <--
	public static int Dp(Context Where, float Value) {
		return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, Value, Where.getResources().getDisplayMetrics()));
	}

	// --> Views <--
	public static TextView Text(Context Where, String Value, float Size, int Color, int Weight) {
		TextView View = new TextView(Where);
		View.setText(Value);
		View.setTextSize(Size);
		View.setTextColor(Color);
		View.setTypeface(Font(Where, Weight));
		View.setIncludeFontPadding(false);
		if (Size >= 20) View.setLetterSpacing(-0.02f);
		return View;
	}

	public static TextView Line(Context Where, String Value, float Size, int Color, int Weight) {
		TextView View = Text(Where, Value, Size, Color, Weight);
		View.setSingleLine(true);
		View.setEllipsize(TextUtils.TruncateAt.END);
		return View;
	}

	public static ImageView Icon(Context Where, int Resource, int Size, int Tint) {
		ImageView View = new ImageView(Where);
		View.setImageResource(Resource);
		View.setImageTintList(ColorStateList.valueOf(Tint));
		View.setScaleType(ImageView.ScaleType.FIT_CENTER);
		int Pad = Dp(Where, 8);
		View.setPadding(Pad, Pad, Pad, Pad);
		View.setLayoutParams(new android.widget.LinearLayout.LayoutParams(Dp(Where, Size) + Pad * 2, Dp(Where, Size) + Pad * 2));
		View.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, null));
		return View;
	}

	public static ImageView Art(Context Where, int Radius) {
		ImageView View = new ImageView(Where);
		View.setBackground(Round(Raised, Dp(Where, Radius)));
		View.setClipToOutline(true);
		View.setScaleType(ImageView.ScaleType.CENTER_CROP);
		return View;
	}

	public static void Placeholder(ImageView View, int Resource) {
		View.setTag(null);
		Art.ShowPlaceholder(View, Resource);
	}

	public static GradientDrawable Round(int Color, float Radius) {
		GradientDrawable Shape = new GradientDrawable();
		Shape.setColor(Color);
		Shape.setCornerRadius(Radius);
		return Shape;
	}

	public static GradientDrawable Gradient(int[] Colors, float Radius, GradientDrawable.Orientation Way) {
		GradientDrawable Shape = new GradientDrawable(Way, Colors);
		Shape.setCornerRadius(Radius);
		return Shape;
	}

	public static void Press(View Target) {
		// --> Note: the soft light that spreads from your finger on anything tappable
		Target.setForeground(new RippleDrawable(ColorStateList.valueOf(0x1FFFFFFF), null, new ColorDrawable(Color.WHITE)));
		Target.setClickable(true);
	}

	public static void Bounce(View Target) {
		// --> Note: things you press sink a little and spring back, so taps feel physical
		Target.setOnTouchListener((View, Event) -> {
			int Action = Event.getActionMasked();
			if (Action == android.view.MotionEvent.ACTION_DOWN) View.animate().scaleX(0.95f).scaleY(0.95f).setDuration(110).setInterpolator(Ease).start();
			if (Action == android.view.MotionEvent.ACTION_UP || Action == android.view.MotionEvent.ACTION_CANCEL) View.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(Spring).start();
			return false;
		});
	}

	public static android.view.animation.LayoutAnimationController Arrive(Context Where) {
		// --> Note: list rows slide up and fade in one after another when a page opens
		android.view.animation.AnimationSet Motion = new android.view.animation.AnimationSet(true);
		android.view.animation.AlphaAnimation Fade = new android.view.animation.AlphaAnimation(0f, 1f);
		android.view.animation.TranslateAnimation Rise = new android.view.animation.TranslateAnimation(0, 0, Dp(Where, 14), 0);
		Motion.addAnimation(Fade);
		Motion.addAnimation(Rise);
		Motion.setDuration(320);
		Motion.setInterpolator(Ease);
		android.view.animation.LayoutAnimationController Controller = new android.view.animation.LayoutAnimationController(Motion, 0.06f);
		Controller.setOrder(android.view.animation.LayoutAnimationController.ORDER_NORMAL);
		return Controller;
	}

	public static TextView Pill(Context Where, String Label, boolean On) {
		TextView View = Text(Where, Label, 13, On ? Bg : Color.WHITE, 600);
		View.setGravity(Gravity.CENTER);
		View.setPadding(Dp(Where, 14), Dp(Where, 8), Dp(Where, 14), Dp(Where, 8));
		GradientDrawable Shape = Round(On ? Accent : Color.TRANSPARENT, Dp(Where, 18));
		if (!On) Shape.setStroke(Dp(Where, 1), Line);
		View.setBackground(Shape);
		Press(View);
		return View;
	}

	public static TextView Button(Context Where, String Label, int IconRes, boolean Primary) {
		TextView View = Text(Where, Label, 14, Primary ? Bg : Color.WHITE, 700);
		View.setGravity(Gravity.CENTER);
		View.setPadding(Dp(Where, 18), Dp(Where, 12), Dp(Where, 20), Dp(Where, 12));
		View.setBackground(Primary ? Gradient(Brand, Dp(Where, 24), GradientDrawable.Orientation.TL_BR) : Round(Raised, Dp(Where, 24)));
		Bounce(View);
		if (IconRes != 0) {
			Drawable Picture = Where.getDrawable(IconRes);
			if (Picture != null) {
				Picture = Picture.mutate();
				Picture.setTint(Primary ? Bg : Color.WHITE);
				Picture.setBounds(0, 0, Dp(Where, 18), Dp(Where, 18));
				View.setCompoundDrawables(Picture, null, null, null);
				View.setCompoundDrawablePadding(Dp(Where, 8));
			}
		}

		Press(View);
		View.setClipToOutline(true);
		return View;
	}

	public static View PlayCircle(Context Where, int Size, boolean Playing) {
		ImageView View = new ImageView(Where);
		View.setImageResource(Playing ? R.drawable.ic_pause : R.drawable.ic_play);
		View.setImageTintList(ColorStateList.valueOf(Bg));
		View.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
		View.setBackground(Gradient(Brand, Dp(Where, Size) / 2f, GradientDrawable.Orientation.TL_BR));
		View.setElevation(Dp(Where, 6));
		View.setClipToOutline(true);
		Press(View);
		Bounce(View);
		return View;
	}

	public static View Gap(Context Where, int Width, int Height) {
		View Space = new View(Where);
		Space.setLayoutParams(new android.widget.LinearLayout.LayoutParams(Width < 0 ? 0 : Dp(Where, Width), Dp(Where, Height), Width < 0 ? 1 : 0));
		return Space;
	}

	// --> Colors from artwork <--
	public static int Darken(int Color, float Amount) {
		float[] Hsv = new float[3];
		android.graphics.Color.colorToHSV(Color, Hsv);
		Hsv[2] = Hsv[2] * (1 - Amount);
		return android.graphics.Color.HSVToColor(Hsv);
	}

	public static int Mix(int From, int To, float Amount) {
		int R = Math.round(Color.red(From) + (Color.red(To) - Color.red(From)) * Amount);
		int G = Math.round(Color.green(From) + (Color.green(To) - Color.green(From)) * Amount);
		int B = Math.round(Color.blue(From) + (Color.blue(To) - Color.blue(From)) * Amount);
		return Color.rgb(R, G, B);
	}

	// --> The little playing animation next to the current song <--
	public static final class Bars extends View {
		private final Paint Brush = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final RectF Bar = new RectF();
		private boolean Moving;

		public Bars(Context Where) {
			super(Where);
			Brush.setColor(Accent);
		}

		public void SetMoving(boolean On) {
			Moving = On;
			invalidate();
		}

		@Override
		protected void onDraw(Canvas Paper) {
			float Width = getWidth();
			float Height = getHeight();
			float Each = Width / 5f;
			long Now = System.currentTimeMillis();
			for (int Index = 0; Index < 3; Index++) {
				float Level = Moving ? 0.35f + 0.65f * (float) Math.abs(Math.sin(Now / (260.0 + Index * 70) + Index * 1.7)) : new float[] { 0.45f, 0.8f, 0.6f }[Index];
				float Left = Index * Each * 2;
				Bar.set(Left, Height * (1 - Level), Left + Each, Height);
				Paper.drawRoundRect(Bar, Each / 2, Each / 2, Brush);
			}

			if (Moving && isAttachedToWindow()) postInvalidateDelayed(50);
		}
	}
}
