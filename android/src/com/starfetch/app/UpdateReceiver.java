package com.starfetch.app;

// --> Imports <--
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

public class UpdateReceiver extends BroadcastReceiver {
	// --> Functions <--
	@Override
	public void onReceive(Context Where, Intent What) {
		// --> Note: Android reports back on the update; the first time it asks you to confirm, later ones go through by themselves
		int Status = What.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
		if (Status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
			Intent Confirm = What.getParcelableExtra(Intent.EXTRA_INTENT);
			if (Confirm == null) return;

			Confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			try {
				Where.startActivity(Confirm);
			} catch (Exception Error) {
				Updater.Say(Where, "A Starfetch update is ready. Open Starfetch to install it.");
			}

			return;
		}

		if (Status == PackageInstaller.STATUS_SUCCESS || Status == PackageInstaller.STATUS_FAILURE_ABORTED) return;

		String Message = What.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
		Updater.Say(Where, "The Starfetch update didn't install" + (Message == null ? "." : ": " + Message));
	}
}
