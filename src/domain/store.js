function clone(value) {
  return JSON.parse(JSON.stringify(value));
}

function createStore(limit = 500) {
  const state = {
    sensorEvents: [],
    warningDecisions: [],
    departmentActions: [],
    brokerMessages: [],
  };

  function pushLimited(key, record) {
    state[key].push(clone(record));
    if (state[key].length > limit) {
      state[key].shift();
    }
  }

  function upsertById(key, record) {
    const next = clone(record);
    const id = next && next.id;
    if (!id) {
      pushLimited(key, next);
      return;
    }

    const index = state[key].findIndex((item) => item && item.id === id);
    if (index >= 0) {
      state[key][index] = {
        ...state[key][index],
        ...next,
      };
      return;
    }

    pushLimited(key, next);
  }

  return {
    recordSensorEvent(record) {
      upsertById('sensorEvents', record);
    },
    recordWarningDecision(record) {
      pushLimited('warningDecisions', record);
    },
    recordDepartmentAction(record) {
      pushLimited('departmentActions', record);
    },
    recordBrokerMessage(record) {
      pushLimited('brokerMessages', record);
    },
    snapshot() {
      return clone(state);
    },
    counts() {
      return {
        sensorEvents: state.sensorEvents.length,
        warningDecisions: state.warningDecisions.length,
        departmentActions: state.departmentActions.length,
        brokerMessages: state.brokerMessages.length,
      };
    },
    clear() {
      state.sensorEvents.length = 0;
      state.warningDecisions.length = 0;
      state.departmentActions.length = 0;
      state.brokerMessages.length = 0;
    },
  };
}

module.exports = { createStore };
