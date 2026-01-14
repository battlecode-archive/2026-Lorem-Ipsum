import subprocess
import random
import json
import time
import sys
import re

# ================= CONFIGURATION =================

# 1. THE OPPONENT POOL
# You generally want to tune against 'examplefuncsplayer' AND your previous versions.
OPPONENTS = [
    "botv1fighter4RUSH", 
    "botv1fighter4"
    # "mybot_v1"  <-- Uncomment this when you have a compiled previous version!
]

# 2. YOUR MAP POOL (Transcribed from your screenshot)
# Note: We strip the '.map26' extension.
MAPS = [
    "arrows",
    "Cat",
    "cats walled off",
    "cheesefarm",
    "cheeseguardians",
    "dirtfulcat",
    "dirtpassageway",
    "evileye",
    "forced co-op",
    "idk",
    "keepout",
    "Lots of Cheese Lol",
    "Meow",
    "Nofreecheese",
    "Open",
    "pipes",
    "popthecork",
    "rift",
    "sittingducks",
    "starvation",
    "thunderdome",
    "Towers",
    "trapped",
    "wallsofparadis",
    "ZeroDay"
]

# 3. PARAMETERS TO TUNE (Matched to your Constants.java)
PARAMS = {
    # FORMAT: "Java Property Name": {val, min, max, scale}
    
    # Economy
    "bc.tune.allowBuild":      {"val": 50,   "min": 10,   "max": 200,  "scale": 10},
    "bc.tune.kingSpawnCheese": {"val": 350,  "min": 100,  "max": 1000, "scale": 50},
    "bc.tune.spawnNewKing":    {"val": 1800, "min": 500,  "max": 2500, "scale": 200},
    
    # Mining
    "bc.tune.maxRawCheese":    {"val": 40,   "min": 10,   "max": 100,  "scale": 5},
    "bc.tune.mineDirt":        {"val": 300,  "min": 50,   "max": 1000, "scale": 50},
    
    # Combat / Micro
    "bc.tune.ratSafety":       {"val": 500,  "min": 100,  "max": 2000, "scale": 100},
    "bc.tune.scoutCatLure":    {"val": 10,   "min": 2,    "max": 50,   "scale": 2},
    "bc.tune.catLureDist":     {"val": 50,   "min": 10,   "max": 200,  "scale": 10},
    "bc.tune.maxCheeseAttack": {"val": 16,   "min": 5,    "max": 50,   "scale": 2},
    "bc.tune.maxAttackTime":   {"val": 5,    "min": 1,    "max": 20,   "scale": 1},
    
    # Scouting
    "bc.tune.scoutBorder":     {"val": 5,    "min": 0,    "max": 20,   "scale": 1},
    "bc.tune.scoutResetTime":  {"val": 80,   "min": 20,   "max": 300,  "scale": 10},
    "bc.tune.scoutResetLoc":   {"val": 5,    "min": 1,    "max": 20,   "scale": 1},
}

# 4. TUNING SETTINGS
ITERATIONS = 100       # How many optimization steps to take
BATCH_SIZE = 4         # Games per step (Keep small for speed, e.g., 4 or 6)

# SPSA Hyperparameters
ALPHA = 0.602
GAMMA = 0.101
A_PARAM = 0.1  # Learning Rate
C_PARAM = 0.2  # Exploration

# =================================================

def run_match(params, map_name, opponent_name):
    """
    Runs a single game with safety timeouts and merged output.
    Returns: 1.0 (Win), 0.0 (Loss), 0.5 (Draw/Error)
    """
    # Format Java System Properties
    java_flags = " ".join([f"-D{k}={v}" for k, v in params.items()])
    
    # Construct Gradle Command
    cmd = [
        "./gradlew", "run", 
        f"-PteamA=botv2prospector", 
        f"-PteamB={opponent_name}", 
        f"-Pmaps={map_name}", 
        f"-DjvmArgs={java_flags}"
    ]
    
    # Windows compatibility
    if sys.platform == "win32":
        cmd[0] = "gradlew.bat"

    try:
        # --- MAJOR FIXES HERE ---
        # 1. stderr=subprocess.STDOUT: Merges error logs into standard output so we don't miss anything.
        # 2. timeout=60: If gradle hangs for 60 seconds, kill it.
        # 3. errors='replace': If Java prints garbage chars, don't crash Python.
        result = subprocess.run(
            cmd, 
            stdout=subprocess.PIPE, 
            stderr=subprocess.STDOUT, 
            text=True, 
            timeout=60, 
            errors='replace'
        )
        output = result.stdout
        
        # --- PARSING LOGIC ---
        # 1. Check if WE won
        if re.search(r"botv2prospector \([AB]\) wins", output):
            return 1.0
            
        # 2. Check if OPPONENT won
        elif re.search(f"{re.escape(opponent_name)} \([AB]\) wins", output):
            return 0.0
        
        # 3. Check for Draws
        if "Game is a draw" in output:
            return 0.5

        # Optional: Print why we couldn't find a winner (helper for debugging)
        # print(f"  [DEBUG] No winner found. Output tail: {output[-200:]}")
        return 0.5 

    except subprocess.TimeoutExpired:
        print("  [TIMEOUT] Gradle took too long, skipping match.")
        return 0.5
    except Exception as e:
        print(f"  [System Error] {e}")
        return 0.5

def evaluate_batch(params, match_schedule):
    """
    Runs the provided schedule of (map, opponent) tuples.
    Returns the average Loss (1 - WinRate).
    """
    wins = 0
    total = len(match_schedule)
    
    for (map_name, opp_name) in match_schedule:
        # Print a nice status line
        print(f"    vs {opp_name} on '{map_name}'...", end="", flush=True)
        
        start_t = time.time()
        res = run_match(params, map_name, opp_name)
        duration = time.time() - start_t
        
        if res == 1.0: print(f" WIN ({duration:.1f}s)")
        elif res == 0.0: print(f" LOSS ({duration:.1f}s)")
        else: print(f" DRAW ({duration:.1f}s)")
        
        wins += res
        
    win_rate = wins / total
    return 1.0 - win_rate

def clamp(val, config):
    return max(config['min'], min(config['max'], val))

def generate_schedule(batch_size):
    schedule = []
    for _ in range(batch_size):
        m = random.choice(MAPS)
        o = random.choice(OPPONENTS)
        schedule.append((m, o))
    return schedule

def spsa_optimize():
    print(f"=== SPSA TUNER STARTED ===")
    print(f"Maps Loaded: {len(MAPS)}")
    print(f"Opponents: {OPPONENTS}")
    
    # Initialize Parameters from current defaults
    theta = {k: v['val'] for k, v in PARAMS.items()}
    
    try:
        for k in range(1, ITERATIONS + 1):
            # 1. Decay Learning Rates
            a_k = A_PARAM / ((k + 1 + 50) ** ALPHA)
            c_k = C_PARAM / ((k + 1) ** GAMMA)
            
            # 2. Create Perturbation Vector (Delta)
            delta = {}
            theta_plus = {}
            theta_minus = {}
            
            for name, config in PARAMS.items():
                d = 1 if random.random() >= 0.5 else -1
                delta[name] = d
                perturb_amt = c_k * d * config['scale']
                theta_plus[name] = clamp(theta[name] + perturb_amt, config)
                theta_minus[name] = clamp(theta[name] - perturb_amt, config)

            # 3. Generate Schedule (Same maps for both + and -)
            schedule = generate_schedule(BATCH_SIZE)
            
            print(f"\n--- Iteration {k}/{ITERATIONS} ---")
            
            # 4. Evaluate
            print("  [+] Positive Shift:")
            loss_plus = evaluate_batch(theta_plus, schedule)
            
            print("  [-] Negative Shift:")
            loss_minus = evaluate_batch(theta_minus, schedule)
            
            # 5. Update
            ghat = (loss_plus - loss_minus) / (2.0 * c_k)
            print(f"  >> Loss+: {loss_plus:.2f}, Loss-: {loss_minus:.2f}, Grad: {ghat:.4f}")
            
            for name in theta:
                grad_i = ghat * delta[name]
                change = a_k * grad_i * PARAMS[name]['scale']
                theta[name] = clamp(theta[name] - change, PARAMS[name])
                print(f"  {name}: {theta[name]:.2f}")
    except KeyboardInterrupt: # <--- ADD THIS CATCH
        print("\n\n!!! INTERRUPTED BY USER !!!")
        print("Saving current best parameters before exiting...")

    print("\n=== OPTIMIZATION COMPLETE ===")
    print(json.dumps(theta, indent=2))

if __name__ == "__main__":
    spsa_optimize()