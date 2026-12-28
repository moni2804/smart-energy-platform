import glob
import hashlib
import json
import os
import random
import time
from datetime import datetime, timedelta
from urllib.request import Request, urlopen
from urllib.error import URLError
from zoneinfo import ZoneInfo

import pika

RABBIT_HOST = os.getenv("RABBITMQ_HOST", "localhost")
RABBIT_USER = os.getenv("RABBITMQ_USER", "guest")
RABBIT_PASSWORD = os.getenv("RABBITMQ_PASSWORD", "")
DEVICE_SERVICE_URL = os.getenv("DEVICE_SERVICE_URL", "http://localhost:8082")
INTERVAL_SECONDS = int(os.getenv("SIMULATOR_INTERVAL_SECONDS", "600"))
TIME_ZONE = ZoneInfo("Europe/Bucharest")
QUEUE = os.getenv("MEASUREMENTS_QUEUE", "device.measurements.queue")
# Several simulators (Client 1..N) can run in parallel. Each one simulates only the devices
# whose stable hash falls in its partition, so no device is simulated twice.
# In Docker Swarm: SIMULATOR_INDEX={{.Task.Slot}}, SIMULATOR_COUNT=<replicas>.
SIMULATOR_INDEX = int(os.getenv("SIMULATOR_INDEX", "1"))
SIMULATOR_COUNT = max(1, int(os.getenv("SIMULATOR_COUNT", "1")))
STATE_FILE = os.getenv("STATE_FILE", ".initialized_devices.json")
STATE_BASE, STATE_EXT = os.path.splitext(STATE_FILE)
OWN_STATE_FILE = f"{STATE_BASE}.{SIMULATOR_INDEX}{STATE_EXT}"
TAG = f"[SIMULATOR {SIMULATOR_INDEX}/{SIMULATOR_COUNT}]"
DISCOVERY_INTERVAL_SECONDS = 5
DEVICE_BASE_LOADS = {}


def connect_rabbitmq():
    credentials = pika.PlainCredentials(RABBIT_USER, RABBIT_PASSWORD)
    params = pika.ConnectionParameters(host=RABBIT_HOST, credentials=credentials, heartbeat=60)
    connection = pika.BlockingConnection(params)
    channel = connection.channel()
    channel.queue_declare(queue=QUEUE, durable=True)
    return connection, channel


def discover_devices():
    request = Request(DEVICE_SERVICE_URL.rstrip("/") + "/internal/devices/simulator")
    with urlopen(request, timeout=5) as response:
        devices = json.loads(response.read().decode("utf-8"))
    return [d for d in devices if d.get("id") and belongs_to_me(d["id"])]


def belongs_to_me(device_id):
    """Stable partitioning (md5, not Python's randomized hash()): device -> simulator 1..N."""
    bucket = int(hashlib.md5(str(device_id).encode("utf-8")).hexdigest(), 16) % SIMULATOR_COUNT
    return bucket + 1 == SIMULATOR_INDEX


def consumption_for(device_id, timestamp):
    hour = timestamp.hour
    # Choose a random base load once per device for this simulator process.
    base = DEVICE_BASE_LOADS.setdefault(device_id, random.uniform(0.22, 0.48))
    factor = 0.55 if hour < 6 else (1.35 if 17 <= hour <= 22 else 1.0)
    return round(max(0.01, base * factor + random.uniform(-0.035, 0.045)), 4)


def publish(channel, device, timestamp):
    value = consumption_for(device["id"], timestamp)
    payload = {
        "timestamp": timestamp.isoformat(),
        "device_id": device["id"],
        "user_id": device.get("userId"),
        "measurement_value": value,
        "max_consumption": device.get("maxConsumption", device.get("max_consumption")),
        "simulator": SIMULATOR_INDEX,
    }
    channel.basic_publish(
        exchange="", routing_key=QUEUE, body=json.dumps(payload).encode("utf-8"),
        properties=pika.BasicProperties(delivery_mode=2, content_type="application/json")
    )
    print(TAG, "Published measurement:", payload, flush=True)


def backfill_device(channel, device):
    # Seed exactly one complete local day so the client chart is populated on first run.
    now = datetime.now(TIME_ZONE).replace(second=0, microsecond=0)
    first = (now - timedelta(days=1)).replace(minute=(now.minute // 10) * 10)
    for step in range(144):
        publish(channel, device, first + timedelta(minutes=10 * step))
    print(f"{TAG} Generated 24 hours of demo history for {device.get('name', device['id'])}", flush=True)


def load_initialized_devices():
    # Union of the state files of ALL simulators: if SIMULATOR_COUNT changes and a device moves to
    # another simulator, its demo history is not generated a second time.
    initialized = set()
    for path in glob.glob(f"{STATE_BASE}.*{STATE_EXT}") + [STATE_FILE]:
        try:
            with open(path, "r", encoding="utf-8") as state_file:
                initialized.update(json.load(state_file))
        except (OSError, ValueError):
            pass
    return initialized


def save_initialized_devices(device_ids):
    directory = os.path.dirname(OWN_STATE_FILE)
    if directory:
        os.makedirs(directory, exist_ok=True)
    temporary = OWN_STATE_FILE + ".tmp"
    with open(temporary, "w", encoding="utf-8") as state_file:
        json.dump(sorted(device_ids), state_file)
    os.replace(temporary, OWN_STATE_FILE)


def main():
    initialized_devices = load_initialized_devices()
    print(f"{TAG} started; simulates the devices of partition {SIMULATOR_INDEX} out of {SIMULATOR_COUNT}", flush=True)
    connection = None
    channel = None
    next_measurement_at = 0
    while True:
        try:
            if connection is None or not connection.is_open:
                connection, channel = connect_rabbitmq()

            devices = discover_devices()
            for device in devices:
                if device["id"] not in initialized_devices:
                    backfill_device(channel, device)
                    initialized_devices.add(device["id"])
                    save_initialized_devices(initialized_devices)

            now_epoch = time.time()
            if devices and now_epoch >= next_measurement_at:
                now = datetime.now(TIME_ZONE).replace(second=0, microsecond=0)
                for device in devices:
                    publish(channel, device, now)
                next_measurement_at = now_epoch + INTERVAL_SECONDS
            elif not devices:
                print("No devices found yet; waiting for Device Service", flush=True)

            # Discover newly-created devices quickly, independently of the 10-minute
            # measurement cadence. A new device receives its own 24-hour demo history.
            time.sleep(DISCOVERY_INTERVAL_SECONDS)
        except Exception as exc:
            print("Simulator retrying after error:", exc, flush=True)
            try:
                if connection and connection.is_open:
                    connection.close()
            except Exception:
                pass
            connection = None
            channel = None
            time.sleep(5)


if __name__ == "__main__":
    main()
