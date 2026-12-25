/**
 * Home page showcase: only the Ampli apps that are on Google Play (production or testing), as listed in Play Console.
 * Screens in public/img/apps are the real Play Store listing screenshots of each app. Keep in step with Play Console.
 */
export type Showcase = {
  id: string;
  tint: "mp3" | "dnd" | "jn" | "mh" | "cc";
  name: string;
  short: string;
  pkg: string;
  icon: string;
  /** live = in Play production; test = internal or closed testing on Play. */
  status: { tone: "live" | "test"; label: string };
  price: string;
  /** Screen shape: phone (9:16), wide (16:9) or table (2:1). */
  shape?: "wide" | "table";
  intro: string;
  shots: { src: string; caption: string }[];
  features: { icon: string; title: string; body: string; pro?: boolean }[];
};

export const playUrl = (pkg: string) => `https://play.google.com/store/apps/details?id=${pkg}`;

const shot = (src: string, caption: string) => ({ src: `/img/apps/${src}.webp`, caption });

export const showcase: Showcase[] = [
  {
    id: "music",
    tint: "mp3",
    name: "Ampli: Offline Music Player",
    short: "MP3 Player",
    pkg: "com.vikash.ampli",
    icon: "/img/apps/icon-mp3.webp",
    status: { tone: "live", label: "Live on Google Play" },
    price: "Free · Pro ₹299 once",
    intro: "An offline music player for the songs already on your phone. No account, no monthly fee: pay once for Pro and keep it for life.",
    shots: [
      shot("mp3-3", "Your music, no monthly fee"),
      shot("mp3-0", "Home screen widgets"),
      shot("mp3-1", "Your look, your colours"),
      shot("mp3-2", "Stories in Hindi"),
      shot("mp3-4", "Made for the car"),
      shot("mp3-5", "And so much more"),
      shot("mp3-6", "Hear every detail"),
      shot("mp3-7", "A record player for every song"),
    ],
    features: [
      { icon: "🎧", title: "Offline, no account", body: "Plays the songs and videos on your phone. Your music never leaves it." },
      { icon: "🎚️", title: "10-band equalizer", body: "Bass boost, 3D surround, Hi-Res FLAC and bit-perfect USB DAC output.", pro: true },
      { icon: "💿", title: "Now Playing styles", body: "Record player, cassette and more, with seek bars and themes in your colours." },
      { icon: "🚗", title: "Car mode", body: "Opens by itself on car Bluetooth. Android Auto and Chromecast built in." },
      { icon: "📖", title: "Stories in Hindi", body: "Ramayan, Mahabharat, Vikram-Betal and more. First 5 episodes of every series free." },
      { icon: "🧩", title: "Widgets and tools", body: "Glass cassette widgets, sleep timer, lyrics, tag editor, ringtone maker, Wi-Fi transfer." },
    ],
  },
  {
    id: "donotdie",
    tint: "dnd",
    name: "Do Not Die: Impossible Traps",
    short: "Do Not Die",
    pkg: "com.ampli.oopsnaut",
    icon: "/img/apps/icon-dnd.webp",
    status: { tone: "live", label: "Live on Google Play" },
    price: "Free game",
    shape: "wide",
    intro: "Luna, a tiny space cat in a glass helmet, has crashed on the weirdest planet in the galaxy. The way home is 1000 levels long, and every level is lying to her.",
    shots: [
      shot("dnd-7", "1000 levels. 10 bosses. One rule: do not die."),
      shot("dnd-0", "Level 100: a dinosaur that breathes fire"),
      shot("dnd-1", "You can see home. Then home grows legs."),
      shot("dnd-2", "Expect to die. A lot."),
      shot("dnd-3", "Run. The Crocodile King is hungry."),
      shot("dnd-4", "A sea monster, on land"),
      shot("dnd-5", "The Robot Titan's laser is hunting you"),
      shot("dnd-6", "Snow monster, avalanche and wind at once"),
    ],
    features: [
      { icon: "🪤", title: "Every floor lies", body: "Floors fall away, spikes pop out, trees snap and houses run off." },
      { icon: "🐊", title: "10 bosses", body: "A fire dinosaur, the Crocodile King, a Robot Titan and more." },
      { icon: "🏁", title: "1000 levels", body: "Short, fast levels. Die, laugh, try again in one tap." },
      { icon: "🐱", title: "Meet Luna", body: "A tiny space cat in a glass helmet, trying to get home." },
    ],
  },
  {
    id: "joining",
    tint: "jn",
    name: "Joining (जॉइनिंग)",
    short: "Joining",
    pkg: "com.vikash.joining",
    icon: "/img/apps/icon-joining.webp",
    status: { tone: "test", label: "In testing on Google Play" },
    price: "Free",
    intro: "For people preparing for government jobs. Tell it your education and age once, see which recruitments you can apply for, and track every date after the form.",
    shots: [
      shot("joining-0", "Which recruitment is right for you?"),
      shot("joining-1", "Every exam date in one calendar"),
      shot("joining-2", "Form filled? See the next step here"),
      shot("joining-3", "Your exact age on the recruitment date"),
    ],
    features: [
      { icon: "✅", title: "Eligibility in plain words", body: "Education, age and category checked against the official notice, with the page number." },
      { icon: "📅", title: "One exam calendar", body: "Exam, admit card and result dates, with how many days are left." },
      { icon: "🧾", title: "After the form", body: "Every form you filled, and the next step for each, in one place." },
      { icon: "🗺️", title: "Haryana and Rajasthan first", body: "More states are added one by one, after checking." },
    ],
  },
  {
    id: "mehfil",
    tint: "mh",
    name: "Mehfil",
    short: "Mehfil",
    pkg: "app.mehfil.taash",
    icon: "/img/apps/icon-mehfil.webp",
    status: { tone: "test", label: "In testing on Google Play" },
    price: "Free to play",
    shape: "table",
    intro: "Mehfil brings the card table home. Play Call Break and Kaat Bol, two classic Indian trick-taking games, against smart bots or with friends on the same Wi-Fi.",
    shots: [
      shot("mehfil-0", "Choose a game: Call Break or Kaat Bol"),
      shot("mehfil-1", "Bid your tricks. Spades are always kaat."),
    ],
    features: [
      { icon: "🃏", title: "Call Break and Kaat Bol", body: "Two classic Indian card games, with How to Play for both." },
      { icon: "📶", title: "Friends on Wi-Fi", body: "Play with friends on the same Wi-Fi, or with smart bots." },
      { icon: "🎭", title: "Dress up and stickers", body: "Faces, clothes and cards, a sticker album and meme sounds." },
      { icon: "🪙", title: "Coins never cash out", body: "Just for fun. No real-money play, ever." },
    ],
  },
  {
    id: "calculator",
    tint: "cc",
    name: "Ampli Construction Calculator",
    short: "Construction Calc",
    pkg: "com.ampli.constructioncalc",
    icon: "/img/apps/icon-calc.webp",
    status: { tone: "test", label: "In testing on Google Play" },
    price: "Free · Pro $14.99 once",
    intro: "A fast calculator for carpenters, framers, roofers and DIY builders. Type sizes the way you say them on the job. 16 tools, offline, no ads.",
    shots: [
      shot("calc-0", "16 tools for contractors"),
      shot("calc-1", "Stairs with a drawing"),
      shot("calc-2", "Rafters, pitch and plumb cut"),
      shot("calc-3", "Concrete in yards and bags"),
      shot("calc-4", "Dark mode and large text"),
    ],
    features: [
      { icon: "📏", title: "Feet-inch maths", body: "Add and subtract 5' 6-3/8\" lengths the way you say them." },
      { icon: "🪜", title: "Stairs and rafters", body: "Risers, treads, stringers, pitch and plumb cut, with a drawing." },
      { icon: "🧱", title: "Concrete and studs", body: "Cubic yards, 60 and 80 lb bags, studs on center and board feet." },
      { icon: "🏠", title: "Pro tools", body: "Hip, valley and jack rafters, rake walls and more.", pro: true },
    ],
  },
];

export const pricingRows = showcase.map((a) => ({ name: a.name, status: a.status, price: a.price, pkg: a.pkg }));
