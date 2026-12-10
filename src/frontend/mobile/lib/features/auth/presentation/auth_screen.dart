import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_client.dart';
import '../application/session_controller.dart';

class AuthScreen extends ConsumerStatefulWidget {
  const AuthScreen({super.key});

  @override
  ConsumerState<AuthScreen> createState() => _AuthScreenState();
}

class _AuthScreenState extends ConsumerState<AuthScreen> {
  final _nameController = TextEditingController();
  final _phoneController = TextEditingController();
  final _codeController = TextEditingController();
  bool _registering = true;
  bool _codeRequested = false;
  bool _busy = false;
  String? _notice;
  String? _error;

  @override
  void initState() {
    super.initState();
    _nameController.addListener(_refreshForm);
    _phoneController.addListener(_refreshForm);
    _codeController.addListener(_refreshForm);
  }

  void _refreshForm() {
    if (mounted) setState(() {});
  }

  @override
  void dispose() {
    _nameController.removeListener(_refreshForm);
    _phoneController.removeListener(_refreshForm);
    _codeController.removeListener(_refreshForm);
    _nameController.dispose();
    _phoneController.dispose();
    _codeController.dispose();
    super.dispose();
  }

  Future<void> _sendCode() async {
    setState(() {
      _busy = true;
      _error = null;
      _notice = null;
    });
    try {
      final controller = ref.read(sessionControllerProvider.notifier);
      final response = _registering
          ? await controller.register(
              phone: _phoneController.text.trim(),
              fullName: _nameController.text.trim(),
            )
          : await controller.requestOtp(_phoneController.text.trim());
      if (!mounted) return;
      setState(() {
        _codeRequested = true;
        _notice = response.message;
      });
    } catch (error) {
      if (mounted) setState(() => _error = apiErrorMessage(error));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _verifyCode() async {
    setState(() {
      _busy = true;
      _error = null;
      _notice = null;
    });
    try {
      await ref
          .read(sessionControllerProvider.notifier)
          .verifyOtp(
            phone: _phoneController.text.trim(),
            code: _codeController.text.trim(),
          );
    } catch (error) {
      if (mounted) setState(() => _error = apiErrorMessage(error));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Scaffold(
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 520),
            child: ListView(
              padding: const EdgeInsets.fromLTRB(24, 40, 24, 32),
              children: [
                Container(
                  height: 64,
                  width: 64,
                  alignment: Alignment.center,
                  decoration: BoxDecoration(
                    color: colors.primary,
                    borderRadius: BorderRadius.circular(20),
                  ),
                  child: const Icon(
                    Icons.local_taxi,
                    color: Colors.white,
                    size: 34,
                  ),
                ),
                const SizedBox(height: 22),
                Text(
                  'Bebwa Cabs',
                  style: Theme.of(context).textTheme.headlineMedium?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 8),
                Text(
                  _codeRequested
                      ? 'Enter the verification code sent to your phone.'
                      : 'Move around Nairobi with a ride that fits your day.',
                  style: Theme.of(context).textTheme.bodyLarge?.copyWith(
                    color: colors.onSurfaceVariant,
                  ),
                ),
                const SizedBox(height: 28),
                Card(
                  elevation: 0,
                  child: Padding(
                    padding: const EdgeInsets.all(20),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Text(
                          _codeRequested
                              ? 'Verify your phone'
                              : _registering
                              ? 'Create rider account'
                              : 'Sign in',
                          style: Theme.of(context).textTheme.titleLarge
                              ?.copyWith(fontWeight: FontWeight.w700),
                        ),
                        const SizedBox(height: 18),
                        if (_registering && !_codeRequested) ...[
                          TextField(
                            controller: _nameController,
                            textCapitalization: TextCapitalization.words,
                            textInputAction: TextInputAction.next,
                            decoration: const InputDecoration(
                              labelText: 'Full name',
                              prefixIcon: Icon(Icons.person_outline),
                            ),
                          ),
                          const SizedBox(height: 12),
                        ],
                        TextField(
                          controller: _phoneController,
                          enabled: !_codeRequested,
                          keyboardType: TextInputType.phone,
                          textInputAction: _codeRequested
                              ? TextInputAction.next
                              : TextInputAction.done,
                          decoration: const InputDecoration(
                            labelText: 'Phone number',
                            hintText: '07xx xxx xxx or +254…',
                            prefixIcon: Icon(Icons.phone_outlined),
                          ),
                        ),
                        if (_codeRequested) ...[
                          const SizedBox(height: 12),
                          TextField(
                            controller: _codeController,
                            keyboardType: TextInputType.number,
                            textInputAction: TextInputAction.done,
                            maxLength: 8,
                            decoration: const InputDecoration(
                              labelText: 'One-time code',
                              prefixIcon: Icon(Icons.verified_user_outlined),
                              counterText: '',
                            ),
                          ),
                        ],
                        if (_error != null) ...[
                          const SizedBox(height: 12),
                          _MessageBox(text: _error!, isError: true),
                        ],
                        if (_notice != null) ...[
                          const SizedBox(height: 12),
                          _MessageBox(text: _notice!, isError: false),
                        ],
                        const SizedBox(height: 16),
                        FilledButton(
                          onPressed:
                              _busy ||
                                  _phoneController.text.trim().isEmpty ||
                                  (_registering &&
                                      !_codeRequested &&
                                      _nameController.text.trim().isEmpty) ||
                                  (_codeRequested &&
                                      _codeController.text.trim().isEmpty)
                              ? null
                              : _codeRequested
                              ? _verifyCode
                              : _sendCode,
                          style: FilledButton.styleFrom(
                            minimumSize: const Size.fromHeight(52),
                          ),
                          child: _busy
                              ? const SizedBox.square(
                                  dimension: 20,
                                  child: CircularProgressIndicator(
                                    strokeWidth: 2,
                                  ),
                                )
                              : Text(
                                  _codeRequested
                                      ? 'Verify and continue'
                                      : 'Send code',
                                ),
                        ),
                        if (!_codeRequested) ...[
                          const SizedBox(height: 8),
                          TextButton(
                            onPressed: _busy
                                ? null
                                : () => setState(() {
                                    _registering = !_registering;
                                    _error = null;
                                    _notice = null;
                                  }),
                            child: Text(
                              _registering
                                  ? 'Already have an account? Sign in'
                                  : 'New to Bebwa? Create an account',
                            ),
                          ),
                        ] else ...[
                          TextButton(
                            onPressed: _busy
                                ? null
                                : () => setState(() {
                                    _codeRequested = false;
                                    _codeController.clear();
                                    _error = null;
                                    _notice = null;
                                  }),
                            child: const Text('Change phone number'),
                          ),
                        ],
                      ],
                    ),
                  ),
                ),
                const SizedBox(height: 16),
                Text(
                  'Sign in uses a one-time phone code. Your password is never requested.',
                  textAlign: TextAlign.center,
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: colors.onSurfaceVariant,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _MessageBox extends StatelessWidget {
  const _MessageBox({required this.text, required this.isError});

  final String text;
  final bool isError;

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    final background = isError
        ? colors.errorContainer
        : colors.primaryContainer;
    final foreground = isError
        ? colors.onErrorContainer
        : colors.onPrimaryContainer;
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(12),
      ),
      child: Text(text, style: TextStyle(color: foreground)),
    );
  }
}
