package edu.kuet.returnloop.packaging;

import edu.kuet.returnloop.shared.WebErrors;

enum ContainerState {
    AVAILABLE {
        @Override ContainerState issue() { return BORROWED; }
    },
    BORROWED {
        @Override ContainerState receive() { return RETURNED; }
        @Override ContainerState reportLost() { return RETIRED; }
    },
    RETURNED {
        @Override ContainerState inspect(Condition condition) {
            return switch (condition) {
                case PASS -> CLEANING;
                case DAMAGED -> DAMAGED;
                case SCRAP -> RETIRED;
            };
        }
    },
    CLEANING {
        @Override ContainerState sanitize() { return AVAILABLE; }
    },
    DAMAGED {
        @Override ContainerState repair() { return CLEANING; }
    },
    RETIRED;

    enum Condition { PASS, DAMAGED, SCRAP }
    ContainerState issue() { throw invalid("issue"); }
    ContainerState receive() { throw invalid("receive"); }
    ContainerState inspect(Condition condition) { throw invalid("inspect"); }
    ContainerState reportLost() { throw invalid("report lost"); }
    ContainerState sanitize() { throw invalid("sanitize"); }
    ContainerState repair() { throw invalid("repair"); }

    private RuntimeException invalid(String action) {
        return WebErrors.conflict("Cannot " + action + " a container in state " + name());
    }
}
