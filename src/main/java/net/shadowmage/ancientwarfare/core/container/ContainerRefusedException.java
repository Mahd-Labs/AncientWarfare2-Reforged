package net.shadowmage.ancientwarfare.core.container;

/*
 * Thrown by a container's constructor on the server when the player may not open it (e.g. another player's private
 * mailbox). NetworkHandler.createContainer then opens nothing and writes one debug line, no error.
 */
public class ContainerRefusedException extends RuntimeException {
	public ContainerRefusedException(String message) {
		super(message);
	}
}
