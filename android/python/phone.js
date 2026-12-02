// --> Phone bridge: lets Starfetch's page talk to its engine and to Android <--
(() => {
	// --> Config <--
	const Token = new URLSearchParams(location.search).get("t") || "";
	const Phone = window.Android || null;
	let After = 0;

	// --> Functions <--
	async function Call(Name, Args) {
		// --> Note: starting a download also starts the phone's download notification, which keeps it going if the app closes
		if ((Name === "Add" || Name === "GifAddLink") && Phone && Phone.keepDownloading) Phone.keepDownloading();
		const Response = await fetch(`/call/${Name}`, { method: "POST", headers: { "X-Token": Token, "Content-Type": "application/json" }, body: JSON.stringify(Args) });
		const Data = await Response.json();
		if (!Response.ok) throw new Error(Data.Error || `${Name} failed`);
		return Data.Result;
	}

	// --> Note: a few calls are answered on the phone itself rather than by the engine
	const Local = {
		Paste: async () => (Phone ? Phone.readClipboard() : ""),
		SetFullscreen: async (On) => (Phone ? Phone.setFullscreen(!!On) : false),
	};

	function Answer(Id, Paths) {
		fetch("/answer", { method: "POST", headers: { "X-Token": Token, "Content-Type": "application/json" }, body: JSON.stringify({ Id, Paths }) });
	}

	function Handle(Event) {
		if (Event.Type === "pick") {
			if (Phone) Phone.pick(Event.Id, Event.Multiple, JSON.stringify(Event.Extensions || []));
			else Answer(Event.Id, null);
		}

		if (Event.Type === "open" && Phone) Phone.open(Event.Path);
		if (Event.Type === "scan" && Phone) Phone.scan(Event.Path);
		if (Event.Type === "restart" && Phone) Phone.restart();
		if (Event.Type === "toast" && typeof Toast === "function") Toast(Event.Text);
		if (Event.Type === "signin" && Phone) Phone.signIn(Event.Site, Event.Name, Event.Url, JSON.stringify(Event.Hosts || []), JSON.stringify(Event.Needs || []));
		if (Event.Type === "signout" && Phone) Phone.signOut(JSON.stringify(Event.Hosts || []));
	}

	async function Listen() {
		// --> Note: a long poll; the engine answers as soon as something happens, or after 20 seconds
		for (;;) {
			try {
				const Response = await fetch(`/events?after=${After}`, { headers: { "X-Token": Token } });
				const Data = await Response.json();
				for (const Event of Data.Events || []) {
					After = Math.max(After, Event.Seq);
					Handle(Event);
				}
			} catch (Error) {
				await new Promise((Resolve) => setTimeout(Resolve, 1500));
			}
		}
	}

	// --> Java calls these <--
	window.StarfetchPicked = (Id, PathsJson) => Answer(Id, JSON.parse(PathsJson || "null"));

	window.StarfetchSignedIn = (Kind, CookiesJson) => {
		// --> Note: the sign-in screen hands over the site's cookies, and the engine saves them like the desktop app does
		Call("PhoneSignedIn", [Kind, JSON.parse(CookiesJson || "{}")])
			.then(() => (typeof RefreshInfo === "function" ? RefreshInfo() : null))
			.catch((Error) => (typeof Toast === "function" ? Toast(Error.message) : null));
	};

	window.StarfetchShared = (Text) => {
		// --> Note: a link shared from YouTube, TikTok, Instagram or X lands in the Download box, ready to download
		const Link = (String(Text).match(/https?:\/\/\S+/) || [])[0];
		if (!Link || typeof ShowPage !== "function") return;

		// --> Note: everything goes into the one Download box, which works out the site by itself
		const Box = document.getElementById("Links");
		ShowPage("YouTube");
		if (!Box) return;

		Box.value = Box.value.trim() ? `${Box.value.trim()}\n${Link}` : Link;
		Box.dispatchEvent(new Event("input", { bubbles: true }));
		if (typeof Toast === "function") Toast("Link added. Check the options and press Download.");
	};

	window.StarfetchBack = () => {
		// --> Note: Android's back button closes full view, then the menu, then goes back to the first page
		const Full = document.getElementById("FullView");
		if (Full && !Full.hidden) {
			Full.click();
			return true;
		}

		if (document.body.classList.contains("MenuOpen")) {
			document.body.classList.remove("MenuOpen");
			return true;
		}

		const Active = document.querySelector(".Page.Active");
		if (Active && Active.id !== "Page-YouTube" && typeof ShowPage === "function") {
			ShowPage("YouTube");
			return true;
		}

		return false;
	};

	// --> Main <--
	window.pywebview = { api: new Proxy({}, { get: (_, Name) => Local[Name] || ((...Args) => Call(Name, Args)) }) };
	document.documentElement.classList.add("Phone");
	Listen();
})();
