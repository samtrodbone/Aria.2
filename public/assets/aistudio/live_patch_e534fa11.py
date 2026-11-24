import json
import threading
import os
from pathlib import Path
from typing import Any, Optional

# The live_patch directory inside ARIA's ROOT for persistence
LIVE_PATCH_DIR = ROOT / "live_patch"
LIVE_PATCH_DIR.mkdir(parents=True, exist_ok=True)

class LivePatch:
    def __init__(self, organism: "BCDE") -> None:
        self.o = organism
        self.residues_history_path = LIVE_PATCH_DIR / "residues_history.json"
        self.traits_history_path = LIVE_PATCH_DIR / "traits_history.json"
        self.lock = threading.RLock()
        self.embedding_dim = 512  # or fetch from CFG.embed_model if available

        # Initialize histories
        self.residues_history: list = []
        self.traits_history: list = []
        self.load_histories()

    def load_histories(self) -> None:
        try:
            if self.residues_history_path.exists():
                with self.residues_history_path.open("r", encoding="utf-8") as f:
                    self.residues_history = json.load(f)
            if self.traits_history_path.exists():
                with self.traits_history_path.open("r", encoding="utf-8") as f:
                    self.traits_history = json.load(f)
            print("LivePatch: Loaded histories successfully.")
        except Exception as e:
            print(f"LivePatch load error: {e}")

    def save_histories(self) -> None:
        with self.lock:
            try:
                with self.residues_history_path.open("w", encoding="utf-8") as f:
                    json.dump(self.residues_history[-1000:], f, indent=2)
                with self.traits_history_path.open("w", encoding="utf-8") as f:
                    json.dump(self.traits_history[-1000:], f, indent=2)
                print("LivePatch: Saved histories successfully.")
            except Exception as e:
                print(f"LivePatch save error: {e}")

    def record_residue(self, residue: Residue) -> None:
        # Persist residue snapshot with embedding (if available)
        emb = None
        try:
            if self.o.ltm.broker and CFG.embed_model:
                emb = self.o.ltm._embed(residue.text)
        except Exception:
            emb = None
        entry = {
            "timestamp": residue.timestamp,
            "text": residue.text,
            "intensity": residue.intensity,
            "emotional_valence": residue.emotional_valence,
            "embedding": emb,
        }
        with self.lock:
            self.residues_history.append(entry)
            # Keep to max buffer size
            self.residues_history = self.residues_history[-2000:]
        self.save_histories()

    def record_traits(self) -> None:
        # Persist current trait snapshot
        with self.lock:
            timestamp = time.time()
            snapshot = {
                "ts": timestamp,
                "traits": {k: v for k, v in self.o.observer.traits.items()},
            }
            self.traits_history.append(snapshot)
            self.traits_history = self.traits_history[-2000:]
        self.save_histories()

    def integrate_dream_insight(self, insight: Optional[str]) -> None:
        if not insight or not insight.strip():
            return
        # Feed dream insight into goals and formal kernel formalism

        # Advance intrinsic goals by detecting keywords
        if "loyalty" in insight.lower():
            self.o.goals.advance("loyal_to_right_action", 0.05, note="Dream insight integration")
        if "curiosity" in insight.lower() or "curious" in insight.lower():
            self.o.goals.advance("understand", 0.06, note="Dream insight integration")
        if "caution" in insight.lower():
            self.o.goals.advance("careful", 0.06, note="Dream insight integration")

        # Attempt formal kernel promotion tied to insight keywords
        for keyword in ("loyalty", "curious", "caution"):
            if keyword in insight.lower():
                self.o.formal.state.inject_primitive(keyword, reason="dream-insight")
                self.o.formal._prim_injections.append((time.time(), keyword))

    def embed_and_assess_residues(self) -> None:
        # Use embeddings to find clusters or similarities influencing drives
        embeddings = []
        residues = list(self.o.residues)[-100:]

        # Fetch or compute embeddings, store in Residue objects
        for r in residues:
            if r.embedding is None and CFG.embed_model and self.o.ltm.broker:
                emb = self.o.ltm._embed(r.text)
                r.embedding = emb
            if r.embedding:
                embeddings.append((r, r.embedding))

        # Compute simple similarity clusters; if cluster with high intensity emergent,
        # nudge related traits

        threshold = 0.75  # cosine similarity threshold for cluster

        # A naive grouping approach
        clusters: List[List[Residue]] = []
        from scipy.spatial.distance import cosine  # scipy dependency required

        for r, emb in embeddings:
            placed = False
            for cluster in clusters:
                # Check similarity to first emb in cluster
                cemb = cluster[0].embedding
                if cemb and emb and cosine(emb, cemb) < (1 - threshold):
                    cluster.append(r)
                    placed = True
                    break
            if not placed:
                clusters.append([r])

        # If clustered residues share strong emotional valence, nudge drives
        for cluster in clusters:
            avg_intensity = sum(r.intensity for r in cluster) / len(cluster)
            avg_valence = sum(r.emotional_valence for r in cluster) / len(cluster)
            if avg_intensity > 0.5:
                if avg_valence > 0.2:
                    self.o.observer.nudge_trait("curious", 0.05, "Embedding cluster positive valence")
                elif avg_valence < -0.2:
                    self.o.observer.nudge_trait("careful", 0.05, "Embedding cluster negative valence")

    def integrate_swarm_results(self) -> None:
        # Incorporate latest swarm analysis from residual prompt updates
        swarm_tag = 'swarm'
        for residue in self.o.residues[-30:]:
            if swarm_tag in (residue.tags or []):
                # Simple example: parse causal risk score if present
                # Tags could include more detailed data in practice
                # Here, we simulate increasing carefulness if risk found high

                try:
                    # Let's assume content has a JSON object with risk score (simplified)
                    content = residue.text.lower()
                    if "causal risk" in content:
                        # A dummy extraction of risk number e.g. "causal risk: 0.75"
                        import re
                        match = re.search(r"causal risk[:\s]*([\d.]+)", content)
                        if match:
                            risk_score = float(match.group(1))
                            if risk_score > 0.6:
                                self.o.observer.nudge_trait("careful", 0.07, "Swarm risk result detected")
                            else:
                                self.o.observer.nudge_trait("playful", 0.06, "Swarm low risk enables play")
                except Exception:
                    continue

    def live_patch_cycle(self) -> None:
        """
        Run one full live patch cycle integrating all augmented behaviors.
        """
        print("LivePatch cycle started.")
        with self.lock:
            # Persist current residues and traits snapshots
            for r in self.o.residues[-20:]:
                self.record_residue(r)
            self.record_traits()

            # Embed residues and adjust traits
            try:
                import scipy.spatial.distance  # ensure dependency before call
                self.embed_and_assess_residues()
            except ImportError:
                print("LivePatch: scipy not installed, skipping embedding cluster analysis.")

            # Integrate swarm results from residues
            self.integrate_swarm_results()

            # Integrate latest dream insight into goals and formal kernel
            dream_logs = self.o.dreams.dream_log
            if dream_logs:
                last_dream = dream_logs[-1]
                insight = last_dream.get("insight")
                self.integrate_dream_insight(insight)

        print("LivePatch cycle completed.")

# === Hook the live patch into ARIA's main organism ===

original_bcde_init = BCDE.__init__

def new_bcde_init(self):
    original_bcde_init(self)
    self.live_patch = LivePatch(self)

    # Hook periodic live patching in autonomy loop by overridding _loop method
    original_loop = self._loop

    def patched_loop():
        while not self._stop.is_set():
            try:
                original_loop()
                # After normal maintenance cycle, trigger live patch
                self.live_patch.live_patch_cycle()
            except Exception as exc:
                log_shadow("live_patch_error", {"error": str(exc)})

    self._loop = patched_loop

BCDE.__init__ = new_bcde_init

# === Now ARIA instances will have the live patch integrated seamlessly,
#     preserving the original code entirely but enriched with your requested behaviors. ===
