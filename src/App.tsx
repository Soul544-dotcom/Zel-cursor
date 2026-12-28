const controls = [
  ["D-pad", "Move the cursor (accelerates while held)"],
  ["OK", "Click under the cursor"],
  ["Hold OK 5s", "Toggle Scroll Mode"],
  ["D-pad in Scroll Mode", "Scroll content fast"],
  ["BACK in Scroll Mode", "Exit Scroll Mode"],
  ["BACK in normal mode", "Passes through to the app"],
];

const steps = [
  "Open Zel Cursor and turn on the master switch",
  "Check the target apps (e.g. YouTube)",
  "Tap “Open Accessibility Settings”",
  "Enable the Zel Cursor accessibility service",
  "Open a target app — the cursor appears",
];

export default function App() {
  return (
    <div className="min-h-screen bg-[#0A0E1A] text-slate-200">
      <div className="mx-auto max-w-3xl px-6 py-16">
        <h1 className="text-5xl font-bold text-[#00E5A0]">Zel Cursor</h1>
        <p className="mt-4 text-lg text-slate-400">
          An Android TV accessibility-service virtual mouse. Pick your apps, and the TV remote
          gets a cursor, clicks and fast scrolling on top of them.
        </p>

        <section className="mt-10 rounded-2xl border border-white/10 bg-white/5 p-6">
          <h2 className="text-xl font-semibold text-white">Controls</h2>
          <div className="mt-4 divide-y divide-white/10">
            {controls.map(([k, v]) => (
              <div key={k} className="flex justify-between gap-4 py-2 text-sm">
                <span className="font-mono text-[#00E5A0]">{k}</span>
                <span className="text-right text-slate-300">{v}</span>
              </div>
            ))}
          </div>
        </section>

        <section className="mt-6 rounded-2xl border border-white/10 bg-white/5 p-6">
          <h2 className="text-xl font-semibold text-white">On-TV setup</h2>
          <ol className="mt-4 list-decimal space-y-2 pl-5 text-sm text-slate-300">
            {steps.map((s) => (
              <li key={s}>{s}</li>
            ))}
          </ol>
        </section>

        <section className="mt-6 rounded-2xl border border-white/10 bg-white/5 p-6">
          <h2 className="text-xl font-semibold text-white">Build &amp; install</h2>
          <pre className="mt-4 overflow-x-auto rounded-lg bg-black/40 p-4 text-xs text-slate-300">{`./gradlew assembleDebug
adb connect <TV_IP>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk`}</pre>
          <h3 className="mt-5 text-sm font-semibold text-white">Recovery if the remote gets stuck</h3>
          <pre className="mt-2 overflow-x-auto rounded-lg bg-black/40 p-4 text-xs text-slate-300">{`adb shell settings put secure enabled_accessibility_services ""
adb shell settings put secure accessibility_enabled 0
adb shell am force-stop com.zel.cursor`}</pre>
        </section>

        <p className="mt-8 text-xs text-slate-500">
          Accessibility overlay cursor apps are side-loaded, not Play Store apps.
        </p>
      </div>
    </div>
  );
}
