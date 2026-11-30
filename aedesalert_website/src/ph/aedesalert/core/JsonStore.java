package ph.aedesalert.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;
import java.util.function.UnaryOperator;

/** A small flat-file table: keeps a list in memory and rewrites a JSON file on every change. */
public final class JsonStore<T> {
    private final Path file;
    private final ToLongFunction<T> idOf;
    private final List<T> items = new ArrayList<>();

    public JsonStore(Path file, Function<Map<String, Object>, T> reader, ToLongFunction<T> idOf) throws IOException {
        this.file = file;
        this.idOf = idOf;
        if (Files.exists(file)) {
            for (Object o : Json.asList(Json.parse(Files.readString(file, StandardCharsets.UTF_8)))) items.add(reader.apply(Json.asMap(o)));
        }
    }

    public synchronized List<T> all() { return new ArrayList<>(items); }

    public synchronized T find(long id) {
        return items.stream().filter(x -> idOf.applyAsLong(x) == id).findFirst().orElse(null);
    }

    /** Adds an item built from a freshly assigned id. */
    public synchronized T add(LongFunction<T> factory) {
        long next = items.stream().mapToLong(idOf).max().orElse(0) + 1;
        T item = factory.apply(next);
        items.add(item);
        save();
        return item;
    }

    public synchronized T update(long id, UnaryOperator<T> change) {
        for (int i = 0; i < items.size(); i++) {
            if (idOf.applyAsLong(items.get(i)) == id) {
                T updated = change.apply(items.get(i));
                items.set(i, updated);
                save();
                return updated;
            }
        }
        return null;
    }

    public synchronized boolean remove(long id) {
        boolean removed = items.removeIf(x -> idOf.applyAsLong(x) == id);
        if (removed) save();
        return removed;
    }

    private void save() {
        try {
            StringBuilder sb = new StringBuilder("[\n");
            for (int i = 0; i < items.size(); i++) sb.append(i > 0 ? ",\n" : "").append(Json.stringify(items.get(i)));
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, sb.append("\n]\n"), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save " + file, e);
        }
    }
}
