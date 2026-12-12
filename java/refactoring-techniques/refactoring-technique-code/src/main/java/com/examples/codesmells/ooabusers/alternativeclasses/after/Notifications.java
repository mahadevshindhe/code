package com.examples.codesmells.ooabusers.alternativeclasses.after;

/**
 * Fix: Rename Method and Change Method Signature (Add/Remove Parameter) until both classes match,
 * then Extract Interface. The caller no longer branches: it calls send on whichever Notifier it has.
 */
public class Notifications {

    public interface Notifier {
        void send(String recipient, String message);
    }

    public static class EmailNotifier implements Notifier {
        @Override
        public void send(String recipient, String message) {
            System.out.println("EMAIL to " + recipient + ": [Notification] " + message);
        }
    }

    public static class SmsNotifier implements Notifier {
        @Override
        public void send(String recipient, String message) {
            System.out.println("SMS to " + recipient + ": " + message);
        }
    }

    public void notifyUser(Notifier notifier, String recipient, String message) {
        notifier.send(recipient, message);
    }
}
