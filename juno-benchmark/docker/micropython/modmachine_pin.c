
// Appended to ports/qemu/modmachine.c by docker/Dockerfile. The qemu port has no machine.Pin, because QEMU models no GPIO
// block on the MPS2 machines. This one keeps each pin's level in memory, as the emulated Arduino platform's gpio.cpp does:
// a toggle costs the call and the store.
#include "py/runtime.h"

typedef struct _machine_pin_obj_t {
    mp_obj_base_t base;
    volatile uint8_t level;
} machine_pin_obj_t;

static mp_obj_t machine_pin_make_new(const mp_obj_type_t *type, size_t n_args, size_t n_kw, const mp_obj_t *args) {
    mp_arg_check_num(n_args, n_kw, 1, 2, false);
    machine_pin_obj_t *self = mp_obj_malloc(machine_pin_obj_t, type);
    self->level = 0;
    return MP_OBJ_FROM_PTR(self);
}

static mp_obj_t machine_pin_on(mp_obj_t self_in) {
    ((machine_pin_obj_t *)MP_OBJ_TO_PTR(self_in))->level = 1;
    return mp_const_none;
}
static MP_DEFINE_CONST_FUN_OBJ_1(machine_pin_on_obj, machine_pin_on);

static mp_obj_t machine_pin_off(mp_obj_t self_in) {
    ((machine_pin_obj_t *)MP_OBJ_TO_PTR(self_in))->level = 0;
    return mp_const_none;
}
static MP_DEFINE_CONST_FUN_OBJ_1(machine_pin_off_obj, machine_pin_off);

static const mp_rom_map_elem_t machine_pin_locals_table[] = {
    { MP_ROM_QSTR(MP_QSTR_on), MP_ROM_PTR(&machine_pin_on_obj) },
    { MP_ROM_QSTR(MP_QSTR_off), MP_ROM_PTR(&machine_pin_off_obj) },
    { MP_ROM_QSTR(MP_QSTR_OUT), MP_ROM_INT(1) },
};
static MP_DEFINE_CONST_DICT(machine_pin_locals, machine_pin_locals_table);

MP_DEFINE_CONST_OBJ_TYPE(
    machine_pin_type,
    MP_QSTR_Pin,
    MP_TYPE_FLAG_NONE,
    make_new, machine_pin_make_new,
    locals_dict, &machine_pin_locals
    );

#define MICROPY_PY_MACHINE_EXTRA_GLOBALS { MP_ROM_QSTR(MP_QSTR_Pin), MP_ROM_PTR(&machine_pin_type) },
