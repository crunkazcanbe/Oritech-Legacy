package com.pride.oritech.gui;

/**
 * Client-side stand-in for Oritech's EnergyStatistics (energy storage screens): the synced stored energy is sampled every client
 * tick, the change splits into "in" and "out", and the last 20 samples give the per-second average and peak.
 * ponytail: one net change per tick, so simultaneous in + out show as their difference; sources = 1 while energy flows in.
 */
public class EnergyStats {
    final long[] in = new long[20], out = new long[20];
    int i;
    long last = -1;

    void sample(long e) {
        long d = last < 0 ? 0 : e - last;
        last = e;
        i = (i + 1) % 20;
        in[i] = Math.max(0, d);
        out[i] = Math.max(0, -d);
    }

    long lastIn() { return in[i]; }
    long lastOut() { return out[i]; }
    long avg(long[] a) { long s = 0; for (long v : a) s += v; return s / a.length; }
    long peak(long[] a) { long m = 0; for (long v : a) m = Math.max(m, v); return m; }
}
