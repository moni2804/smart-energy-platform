"""Standalone desktop smart-meter simulator for DS2026 Assignment 2."""
import json
import os
import queue
import random
import threading
import time
import tkinter as tk
from tkinter import ttk, messagebox
from datetime import datetime
from zoneinfo import ZoneInfo

import pika

TZ = ZoneInfo("Europe/Bucharest")
MEASUREMENTS_QUEUE = "device.measurements.queue"


class MeterSimulatorApp:
    def __init__(self, root):
        self.root = root
        self.root.title("DS2026 – Smart Meter Simulator")
        self.root.geometry("760x590")
        self.root.minsize(680, 500)
        self.events = queue.Queue()
        self.stop_event = threading.Event()
        self.worker = None
        self.base_load = None
        self._build_ui()
        self.root.after(150, self._drain_events)
        self.root.protocol("WM_DELETE_WINDOW", self._close)

    def _build_ui(self):
        main = ttk.Frame(self.root, padding=18)
        main.pack(fill="both", expand=True)
        ttk.Label(main, text="Smart Meter Simulator", font=("Segoe UI", 19, "bold")).pack(anchor="w")
        ttk.Label(main, text="Standalone producer – publishes JSON measurements to RabbitMQ", foreground="#555").pack(anchor="w", pady=(2, 16))
        form = ttk.Frame(main)
        form.pack(fill="x")
        self.vars = {
            "host": tk.StringVar(value="localhost"),
            "port": tk.StringVar(value="5672"),
            "username": tk.StringVar(value="dsuser"),
            "password": tk.StringVar(value=os.getenv("RABBITMQ_PASSWORD", "")),
            "device_id": tk.StringVar(),
            "user_id": tk.StringVar(),
            "interval": tk.StringVar(value="600"),
            "base": tk.StringVar(value="0.22–0.48 kWh / 10 min"),
        }
        fields = [
            ("RabbitMQ host", "host"), ("AMQP port", "port"),
            ("RabbitMQ username", "username"), ("RabbitMQ password", "password"),
            ("Device ID (UUID)", "device_id"), ("User ID (optional UUID)", "user_id"),
            ("Interval (seconds; 600 = 10 min)", "interval"),
        ]
        for i, (label, key) in enumerate(fields):
            row, col = divmod(i, 2)
            cell = ttk.Frame(form)
            cell.grid(row=row, column=col, sticky="ew", padx=(0 if col == 0 else 12, 0), pady=6)
            ttk.Label(cell, text=label).pack(anchor="w")
            show = "*" if key == "password" else None
            ttk.Entry(cell, textvariable=self.vars[key], show=show).pack(fill="x", pady=(3, 0))
        form.columnconfigure(0, weight=1)
        form.columnconfigure(1, weight=1)
        ttk.Label(main, text="A random base load is selected when you start. Night consumption is lower; evening consumption is higher.", wraplength=700).pack(anchor="w", pady=(10, 12))
        controls = ttk.Frame(main)
        controls.pack(fill="x", pady=(0, 12))
        self.start_btn = ttk.Button(controls, text="Start simulation", command=self.start)
        self.start_btn.pack(side="left")
        self.stop_btn = ttk.Button(controls, text="Stop", command=self.stop, state="disabled")
        self.stop_btn.pack(side="left", padx=8)
        self.status = tk.StringVar(value="Stopped")
        ttk.Label(controls, textvariable=self.status).pack(side="right")
        ttk.Label(main, text="Published messages", font=("Segoe UI", 11, "bold")).pack(anchor="w")
        self.log = tk.Text(main, height=15, wrap="word", state="disabled", font=("Consolas", 9))
        self.log.pack(fill="both", expand=True, pady=(6, 0))

    def _log(self, text):
        self.events.put(("log", text))

    def _drain_events(self):
        try:
            while True:
                kind, value = self.events.get_nowait()
                if kind == "log":
                    self.log.configure(state="normal")
                    self.log.insert("end", value + "\n")
                    self.log.see("end")
                    self.log.configure(state="disabled")
                elif kind == "status":
                    self.status.set(value)
        except queue.Empty:
            pass
        self.root.after(150, self._drain_events)

    def start(self):
        try:
            port = int(self.vars["port"].get())
            interval = int(self.vars["interval"].get())
            if not 1 <= port <= 65535 or interval < 1:
                raise ValueError
            device_id = self.vars["device_id"].get().strip()
            if not device_id:
                raise ValueError
        except ValueError:
            messagebox.showerror("Invalid configuration", "Enter a device UUID, a valid port and an interval of at least 1 second.")
            return
        self.stop_event.clear()
        self.worker = threading.Thread(target=self._run, daemon=True)
        self.worker.start()
        self.start_btn.configure(state="disabled")
        self.stop_btn.configure(state="normal")
        self.status.set("Connecting…")

    def stop(self):
        self.stop_event.set()
        self.status.set("Stopping…")
        self.stop_btn.configure(state="disabled")

    def _run(self):
        host = self.vars["host"].get().strip()
        port = int(self.vars["port"].get())
        username = self.vars["username"].get()
        password = self.vars["password"].get()
        device_id = self.vars["device_id"].get().strip()
        user_id = self.vars["user_id"].get().strip() or None
        interval = int(self.vars["interval"].get())
        base = random.uniform(0.22, 0.48)
        self._log(f"Random base load for this device: {base:.3f} kWh per 10-minute interval")
        connection = None
        try:
            credentials = pika.PlainCredentials(username, password)
            params = pika.ConnectionParameters(host=host, port=port, credentials=credentials, heartbeat=60, connection_attempts=3, retry_delay=2)
            connection = pika.BlockingConnection(params)
            channel = connection.channel()
            channel.queue_declare(queue=MEASUREMENTS_QUEUE, durable=True)
            self.events.put(("status", "Running"))
            self._log(f"Connected to RabbitMQ {host}:{port}; queue={MEASUREMENTS_QUEUE}")
            while not self.stop_event.is_set():
                now = datetime.now(TZ).replace(second=0, microsecond=0)
                factor = 0.55 if now.hour < 6 else (1.35 if 17 <= now.hour <= 22 else 1.0)
                value = round(max(0.01, base * factor + random.uniform(-0.035, 0.045)), 4)
                payload = {"timestamp": now.isoformat(), "device_id": device_id, "measurement_value": value}
                if user_id:
                    payload["user_id"] = user_id
                channel.basic_publish(exchange="", routing_key=MEASUREMENTS_QUEUE,
                    body=json.dumps(payload).encode("utf-8"),
                    properties=pika.BasicProperties(delivery_mode=2, content_type="application/json"))
                self._log(json.dumps(payload, ensure_ascii=False))
                # Wait interruptibly; default interval is exactly 600 seconds.
                self.stop_event.wait(interval)
        except Exception as exc:
            self._log(f"ERROR: {exc}")
            self.events.put(("status", "Connection error"))
        finally:
            try:
                if connection and connection.is_open:
                    connection.close()
            except Exception:
                pass
            self.events.put(("status", "Stopped"))
            self.root.after(0, lambda: self.start_btn.configure(state="normal"))
            self.root.after(0, lambda: self.stop_btn.configure(state="disabled"))

    def _close(self):
        self.stop_event.set()
        self.root.destroy()


if __name__ == "__main__":
    root = tk.Tk()
    MeterSimulatorApp(root)
    root.mainloop()
