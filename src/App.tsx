/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

export default function App() {
  return (
    <main className="min-h-screen bg-[#0B0E14] text-[#E6EDF3] flex items-center justify-center p-6 font-sans">
      <div className="max-w-lg w-full bg-[#131722] border border-[#2A2E39] rounded-xl p-6 space-y-4">
        <div className="flex items-center justify-between">
          <h1 className="text-lg font-semibold tracking-tight text-[#E6EDF3]">
            Apex Terminal Pro
          </h1>
          <span className="text-xs font-mono px-2 py-1 rounded bg-[#1E222D] text-[#089981] border border-[#2A2E39]">
            Native Android
          </span>
        </div>

        <p className="text-sm text-[#8B949E] leading-relaxed">
          This project targets native Android (Kotlin + Jetpack Compose + Chaquopy Python) inside{' '}
          <code className="text-[#E6EDF3] font-mono">android/</code>. The browser preview cannot execute
          native Android APKs directly.
        </p>

        <div className="bg-[#0B0E14] border border-[#2A2E39] rounded-lg p-3 space-y-2 text-xs font-mono text-[#E6EDF3]">
          <div>python3 -m unittest android/tests/test_mt5_bridge.py</div>
          <div className="text-[#8B949E]">cd android &amp;&amp; ./gradlew assembleDebug</div>
        </div>
      </div>
    </main>
  );
}
