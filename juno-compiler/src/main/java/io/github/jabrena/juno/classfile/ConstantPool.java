package io.github.jabrena.juno.classfile;

import io.github.jabrena.juno.CompileException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ConstantPool {
    public record ClassEntry(int nameIndex) {
    }

    public record NameAndTypeEntry(int nameIndex, int descriptorIndex) {
    }

    public record RefEntry(int classIndex, int nameAndTypeIndex) {
    }

    public record StringEntry(int utf8Index) {
    }

    public record MethodHandleEntry(int referenceKind, int referenceIndex) {
    }

    public record MethodTypeEntry(int descriptorIndex) {
    }

    public record InvokeDynamicEntry(int bootstrapMethodIndex, int nameAndTypeIndex) {
    }

    private final Object[] entries;
    /** The entries {@link #withMethods} appended, which no instruction of the class file names. */
    private final Map<MethodRef, Integer> addedMethods;

    ConstantPool(Object[] entries) {
        this(entries, Map.of());
    }

    private ConstantPool(Object[] entries, Map<MethodRef, Integer> addedMethods) {
        this.entries = entries;
        this.addedMethods = addedMethods;
    }

    /** This pool with a reference to each of {@code methods} appended; every existing index keeps its entry. */
    public ConstantPool withMethods(Collection<MethodRef> methods) {
        Set<MethodRef> missing = new LinkedHashSet<>(methods);
        missing.removeAll(addedMethods.keySet());
        if (missing.isEmpty()) {
            return this;
        }
        List<Object> extended = new ArrayList<>(Arrays.asList(entries));
        Map<MethodRef, Integer> added = new LinkedHashMap<>(addedMethods);
        for (MethodRef method : missing) {
            int first = extended.size();
            extended.add(method.owner());
            extended.add(new ClassEntry(first));
            extended.add(method.name());
            extended.add(method.descriptor());
            extended.add(new NameAndTypeEntry(first + 2, first + 3));
            extended.add(new RefEntry(first + 1, first + 4));
            added.put(method, first + 5);
        }
        return new ConstantPool(extended.toArray(), Map.copyOf(added));
    }

    /** The index of each method {@link #withMethods} appended. */
    public Map<MethodRef, Integer> addedMethods() {
        return addedMethods;
    }

    /** Every method the class file refers to, in constant pool order. */
    public List<MethodRef> methodRefs() {
        List<MethodRef> methods = new ArrayList<>();
        for (int index = 1; index < entries.length; index++) {
            if (entries[index] instanceof RefEntry ref && entry(ref.nameAndTypeIndex()) instanceof NameAndTypeEntry type
                    && utf8(type.descriptorIndex()).startsWith("(")) {
                methods.add(methodRef(index));
            }
        }
        return methods;
    }

    public String utf8(int index) {
        Object value = entry(index);
        if (value instanceof String string) {
            return string;
        }
        throw new CompileException("Constant pool entry " + index + " is not UTF-8 text");
    }

    public String className(int index) {
        Object value = entry(index);
        if (value instanceof ClassEntry classEntry) {
            return utf8(classEntry.nameIndex());
        }
        throw new CompileException("Constant pool entry " + index + " is not a class");
    }

    public MethodRef methodRef(int index) {
        Object value = entry(index);
        if (!(value instanceof RefEntry ref)) {
            throw new CompileException("Constant pool entry " + index + " is not a method reference");
        }
        Object nameAndTypeValue = entry(ref.nameAndTypeIndex());
        if (!(nameAndTypeValue instanceof NameAndTypeEntry nameAndType)) {
            throw new CompileException("Malformed method reference at constant pool entry " + index);
        }
        return new MethodRef(
                className(ref.classIndex()),
                utf8(nameAndType.nameIndex()),
                utf8(nameAndType.descriptorIndex()));
    }

    public MethodHandleRef methodHandle(int index) {
        Object value = entry(index);
        if (!(value instanceof MethodHandleEntry handle)) {
            throw new CompileException("Constant pool entry " + index + " is not a method handle");
        }
        if (handle.referenceKind() < MethodHandleRef.REF_INVOKE_VIRTUAL
                || handle.referenceKind() > MethodHandleRef.REF_INVOKE_INTERFACE) {
            throw new CompileException("Method handle at constant pool entry " + index
                    + " has unsupported reference kind " + handle.referenceKind());
        }
        return new MethodHandleRef(handle.referenceKind(), methodRef(handle.referenceIndex()));
    }

    public FieldHandleRef fieldHandle(int index) {
        Object value = entry(index);
        if (!(value instanceof MethodHandleEntry handle) || handle.referenceKind() != FieldHandleRef.REF_GET_FIELD) {
            throw new CompileException("Constant pool entry " + index + " is not an instance-field getter");
        }
        return new FieldHandleRef(handle.referenceKind(), fieldRef(handle.referenceIndex()));
    }

    public String methodType(int index) {
        Object value = entry(index);
        if (value instanceof MethodTypeEntry methodType) {
            return utf8(methodType.descriptorIndex());
        }
        throw new CompileException("Constant pool entry " + index + " is not a method type");
    }

    public InvokeDynamicRef invokeDynamic(int index) {
        Object value = entry(index);
        if (!(value instanceof InvokeDynamicEntry dynamic)) {
            throw new CompileException("Constant pool entry " + index + " is not an invokedynamic call site");
        }
        Object nameAndTypeValue = entry(dynamic.nameAndTypeIndex());
        if (!(nameAndTypeValue instanceof NameAndTypeEntry nameAndType)) {
            throw new CompileException("Malformed invokedynamic entry at constant pool entry " + index);
        }
        return new InvokeDynamicRef(dynamic.bootstrapMethodIndex(), utf8(nameAndType.nameIndex()),
                utf8(nameAndType.descriptorIndex()));
    }

    public FieldRef fieldRef(int index) {
        Object value = entry(index);
        if (!(value instanceof RefEntry ref)) {
            throw new CompileException("Constant pool entry " + index + " is not a field reference");
        }
        Object nameAndTypeValue = entry(ref.nameAndTypeIndex());
        if (!(nameAndTypeValue instanceof NameAndTypeEntry nameAndType)) {
            throw new CompileException("Malformed field reference at constant pool entry " + index);
        }
        return new FieldRef(
                className(ref.classIndex()),
                utf8(nameAndType.nameIndex()),
                utf8(nameAndType.descriptorIndex()));
    }

    public int integer(int index) {
        Object value = entry(index);
        if (value instanceof Integer integer) {
            return integer;
        }
        throw new CompileException("Only integer constants are supported by ldc (constant pool entry " + index + ")");
    }

    public boolean isClass(int index) {
        return entry(index) instanceof ClassEntry;
    }

    public boolean isString(int index) {
        return entry(index) instanceof StringEntry;
    }

    public String string(int index) {
        Object value = entry(index);
        if (value instanceof StringEntry stringEntry) {
            return utf8(stringEntry.utf8Index());
        }
        throw new CompileException("Constant pool entry " + index + " is not a String constant (only a literal "
                + "\"...\" is supported by ldc)");
    }

    public boolean isFloat(int index) {
        return entry(index) instanceof Float;
    }

    public float floatValue(int index) {
        Object value = entry(index);
        if (value instanceof Float floatValue) {
            return floatValue;
        }
        throw new CompileException("Constant pool entry " + index + " is not a float");
    }

    public long longValue(int index) {
        Object value = entry(index);
        if (value instanceof Long longValue) {
            return longValue;
        }
        throw new CompileException("Only long constants are supported by ldc2_w (constant pool entry " + index + ")");
    }

    public boolean isDouble(int index) {
        return entry(index) instanceof Double;
    }

    public double doubleValue(int index) {
        Object value = entry(index);
        if (value instanceof Double doubleValue) {
            return doubleValue;
        }
        throw new CompileException("Constant pool entry " + index + " is not a double");
    }

    private Object entry(int index) {
        if (index <= 0 || index >= entries.length || entries[index] == null) {
            throw new CompileException("Invalid constant pool index " + index);
        }
        return entries[index];
    }
}
