package okhttp3;

import java.lang.reflect.Field;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import kotlin.jvm.JvmClassMappingKt;
import kotlin.reflect.KClass;
import okhttp3.internal.EmptyTags;
import okhttp3.internal.Tags;

/** 将 Net 的可变 Map 操作同步到 OkHttp 5 的标签。 */
@SuppressWarnings("KotlinInternalInJava")
final class RequestTagMap extends AbstractMap<Class<?>, Object> {
    private final Object owner;

    RequestTagMap(Request request) {
        owner = request;
    }

    RequestTagMap(Request.Builder builder) {
        owner = builder;
    }

    @Override
    public Object get(Object key) {
        if (!(key instanceof Class<?>)) return null;
        synchronized (owner) {
            return readTags().get(JvmClassMappingKt.getKotlinClass((Class<?>) key));
        }
    }

    @Override
    public boolean containsKey(Object key) {
        return get(key) != null;
    }

    @Override
    public Object put(Class<?> key, Object value) {
        // 与 OkHttp 的 tag 方法一致，写入 null 会移除标签。
        return update(key, value);
    }

    @Override
    public Object remove(Object key) {
        return key instanceof Class<?> ? update((Class<?>) key, null) : null;
    }

    @Override
    public void clear() {
        synchronized (owner) {
            writeTags(EmptyTags.INSTANCE);
        }
    }

    @Override
    public Set<Entry<Class<?>, Object>> entrySet() {
        return new AbstractSet<Entry<Class<?>, Object>>() {
            @Override
            public int size() {
                return keys().size();
            }

            @Override
            public Iterator<Entry<Class<?>, Object>> iterator() {
                Iterator<Class<?>> keys = keys().iterator();
                return new Iterator<Entry<Class<?>, Object>>() {
                    private Class<?> currentKey;

                    @Override
                    public boolean hasNext() {
                        return keys.hasNext();
                    }

                    @Override
                    public Entry<Class<?>, Object> next() {
                        Class<?> key = keys.next();
                        currentKey = key;
                        return new SimpleEntry<Class<?>, Object>(key, get(key)) {
                            @Override
                            public Object setValue(Object value) {
                                Object previous = put(key, value);
                                super.setValue(value);
                                return previous;
                            }
                        };
                    }

                    @Override
                    public void remove() {
                        if (currentKey == null) throw new IllegalStateException();
                        RequestTagMap.this.remove(currentKey);
                        currentKey = null;
                    }
                };
            }
        };
    }

    private <T> Object update(Class<T> key, Object value) {
        KClass<T> type = JvmClassMappingKt.getKotlinClass(key);
        synchronized (owner) {
            Tags tags = readTags();
            Object previous = tags.get(type);
            Tags updated = tags.plus(type, JvmClassMappingKt.getJavaObjectType(type).cast(value));
            if (tags != updated) writeTags(updated);
            return previous;
        }
    }

    private Tags readTags() {
        if (owner instanceof Request) return ((Request) owner).getTags$okhttp();
        return ((Request.Builder) owner).getTags$okhttp();
    }

    private void writeTags(Tags tags) {
        if (owner instanceof Request.Builder) {
            ((Request.Builder) owner).setTags$okhttp(tags);
            return;
        }
        // Request 的公共接口只能读取标签，替换字段才能让 tag() 和 newBuilder() 看到更新。
        try {
            RequestFields.TAGS.set(owner, tags);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("无法更新 OkHttp 请求标签", e);
        }
    }

    private List<Class<?>> keys() {
        Tags tags;
        synchronized (owner) {
            tags = readTags();
        }
        if (tags == EmptyTags.INSTANCE) return Collections.emptyList();

        List<Class<?>> keys = new ArrayList<>();
        try {
            while (tags != EmptyTags.INSTANCE) {
                KClass<?> key = (KClass<?>) LinkedTagFields.KEY.get(tags);
                keys.add(JvmClassMappingKt.getJavaObjectType(key));
                tags = (Tags) LinkedTagFields.NEXT.get(tags);
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("无法遍历 OkHttp 请求标签", e);
        }
        Collections.reverse(keys);
        return keys;
    }

    private static Field field(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("无法访问 OkHttp 请求标签字段 " + name, e);
        }
    }

    private static final class RequestFields {
        private static final Field TAGS = field(Request.class, "tags");
    }

    private static final class LinkedTagFields {
        private static final Class<?> TYPE = EmptyTags.INSTANCE.plus(
                JvmClassMappingKt.getKotlinClass(String.class), "").getClass();
        private static final Field KEY = field(TYPE, "key");
        private static final Field NEXT = field(TYPE, "next");
    }
}
