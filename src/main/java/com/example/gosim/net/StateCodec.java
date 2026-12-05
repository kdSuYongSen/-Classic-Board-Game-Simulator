package com.example.gosim.net;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/**
 * 对局状态的通用编解码器：把引擎对象写成一段紧凑文本，再还原成同类型的新实例。
 * <p>为什么用反射而不是逐个引擎手写序列化：扑克有四种玩法、军棋三种变体，
 * 每种都有几十个字段，手写既慢又容易漏；反射一次写好，所有玩法通用。</p>
 * <p>要点：
 * <ul>
 *   <li>解析时**直接构造对象**（普通类用「无参构造 → 否则用默认参数调用首个构造器」），
 *       所以 record 组件不可反射赋值也不影响；</li>
 *   <li>{@link Random} 这类不可同步的字段跳过，解码后保持构造时的原值；</li>
 *   <li>解码时可按路径改写（{@link Mutator}），用来把对手暗牌从客人视图里抹掉：
 *       路径形如 {@code seats[1].cards}。</li>
 * </ul>
 */
public final class StateCodec {

    /** 路径改写器：拿到「路径 → 解码出的值」，返回最终写回的值。 */
    @FunctionalInterface
    public interface Mutator {
        Object rewrite(String path, Object value);
    }

    private StateCodec() {
    }

    // ---------------------------------------------------------------- 编码

    public static String encode(Object root) {
        return encode(root, path -> true);
    }

    /**
     * 编码对象。
     *
     * @param filter 路径过滤器：返回 false 的路径整段跳过
     */
    public static String encode(Object root, Predicate<String> filter) {
        StringBuilder sb = new StringBuilder();
        writeValue(sb, root, "", filter);
        return sb.toString();
    }

    /** 拼接子路径：根路径为空时不带前导点，读写两侧共用同一套规则。 */
    private static String child(String path, String name) {
        return path.isEmpty() ? name : path + "." + name;
    }

    /** 列表/数组下标的路径：seats[1]，不加点。 */
    private static String index(String path, int i) {
        return path + "[" + i + "]";
    }

    private static void writeValue(StringBuilder sb, Object value, String path, Predicate<String> filter) {
        if (value == null) {
            sb.append('z');
            return;
        }
        if (!filter.test(path)) {
            sb.append('X');
            return;
        }
        if (value instanceof String s) {
            sb.append('S').append(s.length()).append(':').append(s);
            return;
        }
        if (value instanceof Boolean b) {
            sb.append(b ? 'T' : 'F');
            return;
        }
        if (value instanceof Integer i) {
            sb.append('I').append(i);
            return;
        }
        if (value instanceof Long l) {
            sb.append('L').append(l);
            return;
        }
        if (value instanceof Double d) {
            String text = Double.toString(d);
            sb.append('D').append(text.length()).append(':').append(text);
            return;
        }
        if (value instanceof Float f) {
            String text = Double.toString(f.doubleValue());
            sb.append('Y').append(text.length()).append(':').append(text);
            return;
        }
        if (value instanceof Short sh) {
            sb.append('H').append(sh);
            return;
        }
        if (value instanceof Byte by) {
            sb.append('B').append(by);
            return;
        }
        if (value instanceof Character c) {
            sb.append('C').append((int) c.charValue());
            return;
        }
        if (value instanceof Enum<?> e) {
            // 连类型名一起编：RED 在飞行棋和军棋里都存在，只写常量名无法区分
            String type = e.getDeclaringClass().getName();
            String constant = e.name();
            sb.append('E').append(type.length()).append(':').append(type)
                    .append(':').append(constant.length()).append(':').append(constant);
            return;
        }
        if (value instanceof List<?> list) {
            sb.append('P').append(list.size()).append('[');
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                writeValue(sb, list.get(i), index(path, i), filter);
            }
            sb.append(']');
            return;
        }
        if (value instanceof Map<?, ?> map) {
            sb.append('M').append(map.size()).append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                writeValue(sb, e.getKey(), child(path, "key"), filter);
                sb.append('=');
                writeValue(sb, e.getValue(), child(path, "value"), filter);
            }
            sb.append('}');
            return;
        }
        if (value.getClass().isArray()) {
            int len = Array.getLength(value);
            String component = value.getClass().getComponentType().getName();
            sb.append('A').append(component.length()).append(':').append(component)
                    .append('[').append(len).append('[');
            for (int i = 0; i < len; i++) {
                if (i > 0) {
                    sb.append(',');
                }
                writeValue(sb, Array.get(value, i), index(path, i), filter);
            }
            sb.append("]]");
            return;
        }
        if (value instanceof Random) {
            sb.append('X');
            return;
        }
        Class<?> cls = value.getClass();
        if (cls.isRecord()) {
            sb.append('R').append(cls.getName().length()).append(':').append(cls.getName()).append('[');
            RecordComponent[] comps = cls.getRecordComponents();
            for (int i = 0; i < comps.length; i++) {
                if (i > 0) {
                    sb.append(',');
                }
                writeValue(sb, readComponent(value, comps[i]), child(path, comps[i].getName()), filter);
            }
            sb.append(']');
            return;
        }
        sb.append('O').append(cls.getName().length()).append(':').append(cls.getName()).append('{');
        boolean first = true;
        for (Field field : syncFields(cls)) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append(field.getName().length()).append(':').append(field.getName()).append('=');
            writeValue(sb, readField(field, value), child(path, field.getName()), filter);
        }
        sb.append('}');
    }

    // ---------------------------------------------------------------- 解码

    /** 解析成新实例（类型与编码时一致）。 */
    public static <T> T parse(String text, Class<T> type) {
        return parse(text, type, (path, value) -> value);
    }

    /** 解析成新实例，并按路径改写。 */
    @SuppressWarnings("unchecked")
    public static <T> T parse(String text, Class<T> type, Mutator mutator) {
        Cursor cursor = new Cursor(text);
        Object parsed = readValue(cursor, "", mutator);
        if (parsed == null || SKIP == parsed) {
            return null;
        }
        return (T) parsed;
    }

    /** 把编码后的状态写回 target 实例（保持对象身份，面板持有的引用仍然有效）。 */
    public static <T> T decode(String text, T target) {
        return decode(text, target, (path, value) -> value);
    }

    /** 把编码后的状态写回 target 实例，并按路径改写。 */
    public static <T> T decode(String text, T target, Mutator mutator) {
        if (target == null) {
            return null;
        }
        Object parsed = readValue(new Cursor(text), "", mutator);
        if (parsed == null || SKIP == parsed) {
            return target;
        }
        copyFields(parsed, target);
        return target;
    }

    /** 把源对象的字段整体拷到目标对象（final 字段也能写）。 */
    private static void copyFields(Object source, Object target) {
        for (Field field : syncFields(target.getClass())) {
            Object value = readField(field, source);
            try {
                field.setAccessible(true);
                field.set(target, value);
            } catch (IllegalAccessException | IllegalArgumentException ignored) {
                // 类型对不上就保持原值：宁可不同步，也不要把引擎改坏
            }
        }
    }

    // ---------------------------------------------------------------- 内部

    /** 参与同步的字段：非静态、非 transient、跳过 Random。 */
    private static List<Field> syncFields(Class<?> cls) {
        List<Field> out = new ArrayList<>();
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || Modifier.isTransient(f.getModifiers())) {
                    continue;
                }
                if (Random.class.isAssignableFrom(f.getType())) {
                    continue;
                }
                f.setAccessible(true);
                out.add(f);
            }
        }
        return out;
    }

    private static Object readField(Field field, Object owner) {
        try {
            return field.get(owner);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    private static Object readComponent(Object owner, RecordComponent comp) {
        try {
            return comp.getAccessor().invoke(owner);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** 已注册的空壳工厂。 */
    private static final Map<Class<?>, java.util.function.Supplier<?>> FACTORIES = new LinkedHashMap<>();

    /**
     * 注册一个「安全空壳」的构造方式。
     * <p>有些引擎的构造器会做实际初始化（例如按人数发牌），用默认参数调用可能出错；
     * 注册工厂后解码时改用这个更安全的构造方式，真实数据随后由字段覆盖。</p>
     */
    public static void registerFactory(Class<?> cls, java.util.function.Supplier<?> factory) {
        FACTORIES.put(cls, factory);
    }

    /** 构造一个空壳对象：优先注册的工厂，其次无参构造，最后用默认参数调用首个构造器。 */
    private static Object instantiate(Class<?> cls) {
        java.util.function.Supplier<?> factory = FACTORIES.get(cls);
        if (factory != null) {
            Object instance = factory.get();
            if (instance != null) {
                return instance;
            }
        }
        try {
            Constructor<?> ctor = cls.getDeclaredConstructor();
            ctor.setAccessible(true);
            return ctor.newInstance();
        } catch (ReflectiveOperationException ignored) {
            // 退到「默认参数调用首个构造器」
        }
        Constructor<?>[] ctors = cls.getDeclaredConstructors();
        if (ctors.length == 0) {
            throw new IllegalStateException("无法实例化 " + cls.getName());
        }
        Constructor<?> ctor = ctors[0];
        Class<?>[] types = ctor.getParameterTypes();
        Object[] args = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            args[i] = defaultValue(types[i]);
        }
        try {
            ctor.setAccessible(true);
            return ctor.newInstance(args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("无法实例化 " + cls.getName(), e);
        }
    }

    private static Object defaultValue(Class<?> type) {
        if (type == int.class || type == Integer.class) {
            return 0;
        }
        if (type == long.class || type == Long.class) {
            return 0L;
        }
        if (type == double.class || type == Double.class) {
            return 0d;
        }
        if (type == float.class || type == Float.class) {
            return 0f;
        }
        if (type == short.class || type == Short.class) {
            return (short) 0;
        }
        if (type == byte.class || type == Byte.class) {
            return (byte) 0;
        }
        if (type == boolean.class || type == Boolean.class) {
            return Boolean.FALSE;
        }
        if (type == char.class || type == Character.class) {
            return (char) 0;
        }
        if (List.class.isAssignableFrom(type)) {
            return new ArrayList<>();
        }
        if (Map.class.isAssignableFrom(type)) {
            return new LinkedHashMap<>();
        }
        return null;
    }

    /** 文本游标。 */
    private static final class Cursor {
        private final String text;
        private int pos;

        Cursor(String text) {
            this.text = text == null ? "" : text;
        }

        boolean hasNext() {
            return pos < text.length();
        }

        char peek() {
            return text.charAt(pos);
        }

        char next() {
            return text.charAt(pos++);
        }

        void expect(char c) {
            if (hasNext() && text.charAt(pos) == c) {
                pos++;
            }
        }

        /** 读一个整数（允许负号）。 */
        String readIntToken() {
            int start = pos;
            if (hasNext() && text.charAt(pos) == '-') {
                pos++;
            }
            while (hasNext() && Character.isDigit(text.charAt(pos))) {
                pos++;
            }
            return text.substring(start, pos);
        }

        String readString(int length) {
            String s = text.substring(pos, Math.min(pos + length, text.length()));
            pos += length;
            return s;
        }
    }

    /** 标记「这一段被跳过」。 */
    private static final Object SKIP = new Object();

    private static Object readValue(Cursor c, String path, Mutator mutator) {
        if (!c.hasNext()) {
            return null;
        }
        char tag = c.next();
        Object value;
        switch (tag) {
            case 'z' -> value = null;
            case 'X' -> value = SKIP;
            case 'T' -> value = Boolean.TRUE;
            case 'F' -> value = Boolean.FALSE;
            case 'Y' -> {
                int len = Integer.parseInt(c.readIntToken());
                c.expect(':');
                value = Float.parseFloat(c.readString(len));
            }
            case 'I' -> value = Integer.parseInt(c.readIntToken());
            case 'L' -> value = Long.parseLong(c.readIntToken());
            case 'D' -> {
                int len = Integer.parseInt(c.readIntToken());
                c.expect(':');
                value = Double.parseDouble(c.readString(len));
            }
            case 'H' -> value = Short.parseShort(c.readIntToken());
            case 'B' -> value = Byte.parseByte(c.readIntToken());
            case 'C' -> value = (char) Integer.parseInt(c.readIntToken());
            case 'S' -> {
                int len = Integer.parseInt(c.readIntToken());
                c.expect(':');
                value = c.readString(len);
            }
            case 'E' -> {
                int len = Integer.parseInt(c.readIntToken());
                c.expect(':');
                String typeName = c.readString(len);
                c.expect(':');
                int nameLen = Integer.parseInt(c.readIntToken());
                c.expect(':');
                String constName = c.readString(nameLen);
                value = enumValue(typeName, constName);
            }
            case 'P' -> {
                int size = Integer.parseInt(c.readIntToken());
                c.expect('[');
                List<Object> list = new ArrayList<>(Math.max(0, size));
                for (int i = 0; i < size; i++) {
                    if (i > 0) {
                        c.expect(',');
                    }
                    Object item = readValue(c, index(path, i), mutator);
                    list.add(item == SKIP ? null : item);
                }
                c.expect(']');
                value = list;
            }
            case 'A' -> {
                int nameLen = Integer.parseInt(c.readIntToken());
                c.expect(':');
                String componentName = c.readString(nameLen);
                c.expect('[');
                int len = Integer.parseInt(c.readIntToken());
                c.expect('[');
                Class<?> component = classForName(componentName);
                Object array = Array.newInstance(component, len);
                for (int i = 0; i < len; i++) {
                    if (i > 0) {
                        c.expect(',');
                    }
                    Object item = readValue(c, index(path, i), mutator);
                    if (item != SKIP) {
                        Array.set(array, i, item);
                    }
                }
                c.expect(']');
                c.expect(']');
                value = array;
            }
            case 'M' -> {
                int size = Integer.parseInt(c.readIntToken());
                c.expect('{');
                Map<Object, Object> map = new LinkedHashMap<>();
                for (int i = 0; i < size; i++) {
                    if (i > 0) {
                        c.expect(',');
                    }
                    Object key = readValue(c, child(path, "key"), mutator);
                    c.expect('=');
                    Object val = readValue(c, child(path, "value"), mutator);
                    map.put(key, val == SKIP ? null : val);
                }
                c.expect('}');
                value = map;
            }
            case 'R' -> {
                int len = Integer.parseInt(c.readIntToken());
                c.expect(':');
                String className = c.readString(len);
                c.expect('[');
                Class<?> cls = classForName(className);
                RecordComponent[] comps = cls.getRecordComponents();
                Object[] args = new Object[comps.length];
                for (int i = 0; i < comps.length; i++) {
                    if (i > 0) {
                        c.expect(',');
                    }
                    Object v = readValue(c, child(path, comps[i].getName()), mutator);
                    args[i] = v == SKIP ? null : v;
                }
                c.expect(']');
                value = constructRecord(cls, args);
            }
            case 'O' -> {
                int len = Integer.parseInt(c.readIntToken());
                c.expect(':');
                String className = c.readString(len);
                c.expect('{');
                Class<?> cls = classForName(className);
                Object instance = instantiate(cls);
                int count = 0;
                while (c.hasNext() && c.peek() != '}') {
                    if (count > 0) {
                        c.expect(',');
                    }
                    count++;
                    int nlen = Integer.parseInt(c.readIntToken());
                    c.expect(':');
                    String name = c.readString(nlen);
                    c.expect('=');
                    Object v = readValue(c, child(path, name), mutator);
                    if (v != SKIP) {
                        Field field = findField(cls, name);
                        if (field != null) {
                            try {
                                field.setAccessible(true);
                                field.set(instance, v);
                            } catch (IllegalAccessException | IllegalArgumentException ignored) {
                                // 保持构造时的默认值
                            }
                        }
                    }
                }
                c.expect('}');
                value = instance;
            }
            default -> throw new IllegalStateException("未知的状态标记：" + tag);
        }
        if (value == SKIP) {
            return SKIP;
        }
        Object mutated = mutator.rewrite(path, value);
        return mutated;
    }

    private static Field findField(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // 继续往上找
            }
        }
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object constructRecord(Class<?> cls, Object[] args) {
        try {
            Constructor<?> ctor = cls.getDeclaredConstructors()[0];
            ctor.setAccessible(true);
            return ctor.newInstance(args);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static Class<?> classForName(String name) {
        Class<?> primitive = primitiveFor(name);
        if (primitive != null) {
            return primitive;
        }
        try {
            return Class.forName(name);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("找不到类：" + name, e);
        }
    }

    /** 基本类型名 → 基本类型 class（数组可能是 int[] 这种）。 */
    private static Class<?> primitiveFor(String name) {
        return switch (name) {
            case "int" -> int.class;
            case "long" -> long.class;
            case "double" -> double.class;
            case "float" -> float.class;
            case "short" -> short.class;
            case "byte" -> byte.class;
            case "char" -> char.class;
            case "boolean" -> boolean.class;
            default -> null;
        };
    }

    /** 枚举按「类型名 + 常量名」还原：找不到就抛异常，避免悄悄解出错的类型。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumValue(String typeName, String constName) {
        Class<?> cls = classForName(typeName);
        if (!cls.isEnum()) {
            throw new IllegalStateException("不是枚举类型：" + typeName);
        }
        try {
            return Enum.valueOf((Class<Enum>) cls, constName);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("未知枚举：" + typeName + "." + constName, e);
        }
    }


    static {
        registerFactory(com.example.gosim.poker.TexasHoldemGame.class,
                () -> new com.example.gosim.poker.TexasHoldemGame(3));
        registerFactory(com.example.gosim.junqi.JunqiGame.class,
                () -> new com.example.gosim.junqi.JunqiGame(
                        com.example.gosim.junqi.JunqiGame.Mode.OPEN, 0L));
    }

    /** Base64 包装：状态文本里可能出现换行，协议是按行传输的。 */
    public static String toTransport(String state) {
        return Base64.getEncoder().encodeToString(state.getBytes(StandardCharsets.UTF_8));
    }

    /** {@link #toTransport} 的逆操作。 */
    public static String fromTransport(String text) {
        return new String(Base64.getDecoder().decode(text), StandardCharsets.UTF_8);
    }
}
