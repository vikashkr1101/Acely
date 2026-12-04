package com.preppal.ai;

/**
 * Every AI provider failed while writing the questions for a new round, and the user has not agreed
 * to ready-made ones. Nothing is created and no session is spent: the screen tells them the AI is busy
 * and lets them try again or carry on with ready-made questions.
 */
public class AiBusyException extends RuntimeException {

    public AiBusyException() {
        super("Our AI is busy right now, so we couldn't write your questions. Please try again in a minute.");
    }
}
