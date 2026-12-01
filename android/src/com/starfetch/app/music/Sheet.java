package com.starfetch.app.music;

// --> Imports <--
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class Sheet {
	// --> State <--
	private final Activity Owner;
	private final Dialog Box;
	private final LinearLayout Column;
	private final LinearLayout Root;

	// --> Building <--
	public Sheet(Activity Owner) {
		// --> Note: a panel that slides up from the bottom, used for every menu in the player
		this.Owner = Owner;
		Box = new Dialog(Owner);
		Box.requestWindowFeature(Window.FEATURE_NO_TITLE);
		Root = new LinearLayout(Owner);
		Root.setOrientation(LinearLayout.VERTICAL);
		GradientDrawable Back = new GradientDrawable();
		Back.setColor(Look.Surface);
		float Corner = Look.Dp(Owner, 18);
		Back.setCornerRadii(new float[] { Corner, Corner, Corner, Corner, 0, 0, 0, 0 });
		Root.setBackground(Back);
		Root.setPadding(0, Look.Dp(Owner, 10), 0, Look.Dp(Owner, 18));

		View Grip = new View(Owner);
		Grip.setBackground(Look.Round(Look.Line, Look.Dp(Owner, 2)));
		LinearLayout.LayoutParams GripPlace = new LinearLayout.LayoutParams(Look.Dp(Owner, 36), Look.Dp(Owner, 4));
		GripPlace.gravity = Gravity.CENTER_HORIZONTAL;
		GripPlace.bottomMargin = Look.Dp(Owner, 8);
		Root.addView(Grip, GripPlace);

		Column = new LinearLayout(Owner);
		Column.setOrientation(LinearLayout.VERTICAL);
		ScrollView Scroller = new ScrollView(Owner);
		Scroller.addView(Column);
		Root.addView(Scroller, new LinearLayout.LayoutParams(-1, -2));
		Box.setContentView(Root);
	}

	public Sheet Header(Song Cover, int Placeholder, String Title, String Sub) {
		LinearLayout Row = new LinearLayout(Owner);
		Row.setGravity(Gravity.CENTER_VERTICAL);
		Row.setPadding(Look.Dp(Owner, 20), Look.Dp(Owner, 6), Look.Dp(Owner, 20), Look.Dp(Owner, 14));
		if (Cover != null || Placeholder != 0) {
			ImageView Art = Look.Art(Owner, 6);
			if (Cover != null) com.starfetch.app.music.Art.Into(Art, Cover, 160, Placeholder);
			else Look.Placeholder(Art, Placeholder);
			LinearLayout.LayoutParams Place = new LinearLayout.LayoutParams(Look.Dp(Owner, 48), Look.Dp(Owner, 48));
			Place.rightMargin = Look.Dp(Owner, 14);
			Row.addView(Art, Place);
		}

		LinearLayout Words = new LinearLayout(Owner);
		Words.setOrientation(LinearLayout.VERTICAL);
		Words.addView(Look.Line(Owner, Title, 16, Color.WHITE, 700));
		if (Sub != null && !Sub.isEmpty()) {
			TextView Under = Look.Line(Owner, Sub, 13, Look.Muted, 500);
			Under.setPadding(0, Look.Dp(Owner, 4), 0, 0);
			Words.addView(Under);
		}

		Row.addView(Words, new LinearLayout.LayoutParams(0, -2, 1));
		Column.addView(Row);
		View Divider = new View(Owner);
		Divider.setBackgroundColor(Look.Line);
		Column.addView(Divider, new LinearLayout.LayoutParams(-1, 1));
		Column.addView(Look.Gap(Owner, 0, 6));
		return this;
	}

	public Sheet Add(int Icon, String Label, Runnable Action) {
		LinearLayout Row = new LinearLayout(Owner);
		Row.setGravity(Gravity.CENTER_VERTICAL);
		Row.setPadding(Look.Dp(Owner, 20), Look.Dp(Owner, 13), Look.Dp(Owner, 20), Look.Dp(Owner, 13));
		ImageView Picture = new ImageView(Owner);
		Picture.setImageResource(Icon);
		Picture.setImageTintList(android.content.res.ColorStateList.valueOf(Look.Muted));
		LinearLayout.LayoutParams Place = new LinearLayout.LayoutParams(Look.Dp(Owner, 24), Look.Dp(Owner, 24));
		Place.rightMargin = Look.Dp(Owner, 18);
		Row.addView(Picture, Place);
		Row.addView(Look.Line(Owner, Label, 15, Color.WHITE, 500), new LinearLayout.LayoutParams(0, -2, 1));
		Look.Press(Row);
		Row.setOnClickListener(Target -> {
			Box.dismiss();
			Action.run();
		});
		Column.addView(Row);
		return this;
	}

	public Sheet AddView(View Item) {
		Column.addView(Item);
		return this;
	}

	public void Close() {
		Box.dismiss();
	}

	public void Show() {
		Window Frame = Box.getWindow();
		if (Frame != null) {
			Frame.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
			Frame.setGravity(Gravity.BOTTOM);
			Frame.setWindowAnimations(android.R.style.Animation_InputMethod);
			Frame.setDimAmount(0.6f);
			Frame.setNavigationBarColor(Look.Surface);
		}

		// --> Note: long menus (a big queue) scroll instead of covering the whole screen
		int Most = (int) (Owner.getResources().getDisplayMetrics().heightPixels * 0.72f);
		Column.measure(View.MeasureSpec.makeMeasureSpec(Owner.getResources().getDisplayMetrics().widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
		if (Column.getMeasuredHeight() > Most) ((View) Column.getParent()).getLayoutParams().height = Most;
		Box.show();
		if (Frame != null) Frame.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
	}
}
