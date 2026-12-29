package app.pixroost.desktop.video.mp4;

import static app.pixroost.desktop.video.mp4.Mp4Box.require;
import static app.pixroost.desktop.video.mp4.Mp4Constants.AAC_FRAME;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAX_FPS;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAX_SAMPLES;
import static app.pixroost.desktop.video.mp4.Mp4Constants.MAX_SAMPLE_BYTES;

/** Walks sample tables in place, merging tracks by file offset without allocating per-sample objects. */
final class Mp4Samples {
    private final Mp4Box mapping;
    private final Mp4Box sizes;
    private final Mp4Box offsets;
    private final boolean wide;
    private final long fixed;
    private final long chunks;
    private long remaining;
    private long lastSampleMs;

    long lastSampleMs() { return lastSampleMs; }
    private long chunk;
    private long change;
    private long perChunk;
    private long offset;

    Mp4Samples(Mp4Box table, boolean audio, long scale, long duration) {
        remaining = timing(table.full("stts"), audio, scale, duration);
        if (!audio && table.next("stss")) sync(table.full("stss"));
        mapping = table.full("stsc");
        long entries = mapping.u32();
        require(entries > 0 && entries * 12 == mapping.left());
        mapping.expect(1);
        change = 1;
        sizes = table.full("stsz");
        fixed = sizes.u32();
        sizes.expect(remaining);
        require(sizes.left() == (fixed == 0 ? remaining * Integer.BYTES : 0));
        wide = table.next("co64");
        offsets = table.full(wide ? "co64" : "stco");
        chunks = offsets.u32();
        require(chunks > 0 && chunks <= remaining && offsets.left() == chunks * (wide ? Long.BYTES : Integer.BYTES));
        offset = offsets.offset(wide);
        if (audio && table.next("sgpd")) roll(table);
        table.end();
    }

    private long timing(Mp4Box times, boolean audio, long scale, long duration) {
        long runs = times.u32();
        require(runs * 8 == times.left());
        long count = 0;
        long ticks = 0;
        long lastDelta = 0;
        while (times.left() > 0) {
            long samples = times.u32();
            long delta = times.u32();
            count += samples;
            require(samples > 0 && count <= MAX_SAMPLES && delta > 0);
            if (audio) {
                require(delta == AAC_FRAME || (delta < AAC_FRAME && samples == 1 && times.left() == 0));
            } else {
                require(delta * MAX_FPS >= scale);
            }
            ticks += samples * delta;
            lastDelta = delta;
        }
        require(ticks == duration && (audio || count > 1));
        lastSampleMs = (ticks - lastDelta) * Mp4Constants.MILLIS / scale;
        return count;
    }

    private void sync(Mp4Box sync) {
        long count = sync.u32();
        require(count > 0 && count * Integer.BYTES == sync.left());
        sync.expect(1);
        long previous = 1;
        while (sync.left() > 0) {
            long sample = sync.u32();
            require(sample > previous && sample <= remaining);
            previous = sample;
        }
    }

    private void roll(Mp4Box table) {
        var group = table.box("sgpd");
        group.expect(1 << 24);
        require(group.type().equals("roll"));
        group.expect(2);
        group.expect(1);
        require(group.u16() == 0xffff);
        group.end();
        var runs = table.full("sbgp");
        require(runs.type().equals("roll"));
        runs.expect(1);
        runs.expect(remaining);
        runs.expect(1);
        runs.end();
    }

    static void verify(long start, long end, Mp4Samples video, Mp4Samples audio) {
        long cursor = start;
        while (cursor < end) {
            var next = video.offset == cursor ? video : audio;
            require(next != null && next.offset == cursor);
            cursor = next.consume(cursor, end);
        }
        require(video.remaining == 0 && (audio == null || audio.remaining == 0));
    }

    private long consume(long cursor, long end) {
        if (++chunk == change) {
            perChunk = mapping.u32();
            mapping.expect(1);
            if (mapping.left() > 0) {
                change = mapping.u32();
                require(change > chunk && change <= chunks);
            }
        }
        require(perChunk > 0 && perChunk <= remaining);
        for (long i = 0; i < perChunk; i++) {
            long bytes = fixed == 0 ? sizes.u32() : fixed;
            require(bytes > 0 && bytes <= MAX_SAMPLE_BYTES && bytes <= end - cursor);
            cursor += bytes;
        }
        remaining -= perChunk;
        require((remaining == 0) == (chunk == chunks));
        offset = remaining == 0 ? -1 : offsets.offset(wide);
        return cursor;
    }
}
