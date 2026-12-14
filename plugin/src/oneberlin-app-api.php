<?php
/**
 * Plugin Name: OneBerlin App-Schnittstelle
 * Description: Liefert der OneStream-App das laufende Programm mit Titel, Künstler, Album und Cover sowie den Sendeplan. Liest die Metadaten der Mediathek-Dateien, die auch Radio und Streaming nutzen.
 * Version: 1.2.1
 * Author: MB Verlag & Media Sounds – OneBerlin
 */
if ( ! defined( 'ABSPATH' ) ) {
	exit;
}

function obapi_first_meta( $id, $pattern ) {
	$all = get_post_meta( $id );
	foreach ( $all as $k => $vals ) {
		if ( preg_match( $pattern, $k ) && isset( $vals[0] ) ) {
			$v = maybe_unserialize( $vals[0] );
			if ( is_scalar( $v ) && '' !== trim( (string) $v ) ) {
				return trim( (string) $v );
			}
		}
	}
	return '';
}

function obapi_term( $id, $needle ) {
	foreach ( get_object_taxonomies( 'attachment' ) as $tax ) {
		if ( false !== stripos( $tax, $needle ) ) {
			$t = wp_get_object_terms( $id, $tax, array( 'fields' => 'names' ) );
			if ( ! is_wp_error( $t ) && $t ) {
				return $t[0];
			}
		}
	}
	return '';
}

function obapi_cover_url( $v ) {
	if ( '' === $v ) {
		return '';
	}
	if ( ctype_digit( (string) $v ) ) {
		$u = wp_get_attachment_image_url( (int) $v, 'large' );
		return $u ? $u : '';
	}
	return preg_match( '#^https://#', $v ) ? $v : '';
}

/** Kuratierte Musikeinträge (obs_track) über die Mediathek-Datei finden. */
function obapi_curated( $att_id ) {
	$q = get_posts( array( 'post_type' => 'obs_track', 'post_status' => 'publish', 'posts_per_page' => 1, 'meta_key' => '_obs_file', 'meta_value' => (string) $att_id, 'fields' => 'ids' ) );
	return $q ? (int) $q[0] : 0;
}

function obapi_track_post( $pid ) {
	$att    = (int) get_post_meta( $pid, '_obs_file', true );
	$genres = wp_get_object_terms( $pid, 'obs_genre', array( 'fields' => 'names' ) );
	$thumb  = get_post_thumbnail_id( $pid );
	$cover  = $thumb ? (string) wp_get_attachment_image_url( $thumb, 'large' ) : '';
	$len    = 0;
	if ( $att ) {
		$m = wp_get_attachment_metadata( $att );
		$len = (int) ( $m['length'] ?? 0 );
	}
	return array(
		'id'      => $pid,
		'file_id' => $att,
		'title'   => html_entity_decode( get_the_title( $pid ), ENT_QUOTES, 'UTF-8' ),
		'artist'  => (string) get_post_meta( $pid, '_obs_artist', true ),
		'album'   => (string) get_post_meta( $pid, '_obs_album', true ),
		'no'      => (int) get_post_meta( $pid, '_obs_trackno', true ),
		'year'    => (string) get_post_meta( $pid, '_obs_year', true ),
		'genres'  => is_wp_error( $genres ) ? array() : $genres,
		'cover'   => $cover,
		'url'     => $att ? (string) wp_get_attachment_url( $att ) : '',
		'length'  => $len,
	);
}

/** Metadaten einer Audiodatei aus der Mediathek. */
function obapi_track( $id ) {
	$ck = 'obapi_t_' . (int) $id;
	$hit = get_transient( $ck );
	if ( is_array( $hit ) ) {
		return $hit;
	}
	$out = obapi_track_uncached( $id );
	set_transient( $ck, $out, HOUR_IN_SECONDS );
	return $out;
}

function obapi_track_uncached( $id ) {
	$pid = obapi_curated( $id );
	if ( $pid ) {
		$t = obapi_track_post( $pid );
		return array( 'id' => $id, 'title' => $t['title'], 'artist' => $t['artist'], 'album' => $t['album'], 'genre' => implode( ', ', $t['genres'] ), 'cover' => $t['cover'] );
	}
	$post = get_post( $id );
	if ( ! $post || 'attachment' !== $post->post_type ) {
		return array();
	}
	$id3 = wp_get_attachment_metadata( $id );
	$title = obapi_first_meta( $id, '/(^|_)(track_?)?(title|titel|song)(_|$)/i' );
	$artist = obapi_first_meta( $id, '/(artist|kuenstler|künstler|interpret)/i' );
	$album  = obapi_first_meta( $id, '/album/i' );
	$genre  = obapi_first_meta( $id, '/(genre)/i' );
	$cover  = obapi_first_meta( $id, '/(cover|artwork)/i' );
	if ( '' === $artist ) {
		$artist = obapi_term( $id, 'artist' ) ?: obapi_term( $id, 'kuenstler' );
	}
	if ( '' === $album ) {
		$album = obapi_term( $id, 'album' );
	}
	if ( '' === $genre ) {
		$genre = obapi_term( $id, 'genre' );
	}
	if ( '' === $title ) {
		$title = $post->post_title;
	}
	if ( '' === $artist && ! empty( $id3['artist'] ) ) {
		$artist = $id3['artist'];
	}
	if ( '' === $album && ! empty( $id3['album'] ) ) {
		$album = $id3['album'];
	}
	$url = obapi_cover_url( $cover );
	if ( '' === $url ) {
		$thumb = get_post_thumbnail_id( $id );
		if ( $thumb ) {
			$url = (string) wp_get_attachment_image_url( $thumb, 'large' );
		}
	}
	return array(
		'id'     => $id,
		'title'  => $title,
		'artist' => $artist,
		'album'  => $album,
		'genre'  => $genre,
		'cover'  => $url,
	);
}

function obapi_token_id( $src ) {
	if ( ! preg_match( '#/audio/([A-Za-z0-9_-]+)$#', (string) $src, $m ) ) {
		return 0;
	}
	$raw = base64_decode( strtr( $m[1], '-_', '+/' ) );
	return $raw && preg_match( '/^(\d+)\./', $raw, $n ) ? (int) $n[1] : 0;
}

add_action( 'rest_api_init', function () {
	register_rest_route( 'oneberlin-app/v1', '/now', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function () {
			$res  = rest_do_request( new WP_REST_Request( 'GET', '/oneradio/v1/now' ) );
			$data = $res->get_data();
			if ( ! is_array( $data ) ) {
				return new WP_REST_Response( array( 'show' => '', 'current' => null, 'next' => array() ), 200 );
			}
			$add = function ( $item ) {
				if ( ! is_array( $item ) ) {
					return $item;
				}
				$id = obapi_token_id( $item['src'] ?? '' );
				$item['meta'] = $id ? obapi_track( $id ) : new stdClass();
				return $item;
			};
			$data['current'] = isset( $data['current'] ) ? $add( $data['current'] ) : null;
			$data['next']    = array_map( $add, (array) ( $data['next'] ?? array() ) );
			$resp = new WP_REST_Response( $data, 200 );
			$resp->header( 'Cache-Control', 'no-store' );
			return $resp;
		},
	) );
	register_rest_route( 'oneberlin-app/v1', '/login', array(
		'methods'             => 'POST',
		'permission_callback' => '__return_true',
		'callback'            => function ( WP_REST_Request $r ) {
			$u = wp_authenticate( sanitize_text_field( (string) $r->get_param( 'user' ) ), (string) $r->get_param( 'pass' ) );
			if ( is_wp_error( $u ) ) {
				return new WP_REST_Response( array( 'error' => 'Anmeldung fehlgeschlagen. Bitte Benutzername/E-Mail und Passwort prüfen.' ), 401 );
			}
			return array( 'token' => obapi_make_token( $u->ID ), 'name' => $u->display_name, 'plan' => obapi_plan( $u->ID ) );
		},
	) );
	register_rest_route( 'oneberlin-app/v1', '/me', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function ( WP_REST_Request $r ) {
			$uid = obapi_auth( $r );
			if ( ! $uid ) {
				return new WP_REST_Response( array( 'error' => 'Bitte anmelden.' ), 401 );
			}
			$u = get_userdata( $uid );
			$keys = array();
			foreach ( get_user_meta( $uid ) as $k => $v ) {
				if ( preg_match( '/(plan|premium|abo|tier|stufe|obs|onestream|subscr)/i', $k ) ) {
					$keys[ $k ] = mb_substr( (string) $v[0], 0, 120 );
				}
			}
			return array( 'name' => $u->display_name, 'plan' => obapi_plan( $uid ), 'plan_meta' => $keys );
		},
	) );
	register_rest_route( 'oneberlin-app/v1', '/catalog', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function ( WP_REST_Request $r ) {
			$logged = (bool) obapi_auth( $r );
			$data   = get_transient( 'obapi_catalog_v3' );
			if ( ! is_array( $data ) ) {
				$ids = get_posts( array( 'post_type' => 'obs_track', 'post_status' => 'publish', 'posts_per_page' => 500, 'fields' => 'ids', 'orderby' => 'date', 'order' => 'DESC' ) );
				if ( $ids ) {
					update_postmeta_cache( $ids );
					_prime_post_caches( $ids, false, true );
				}
				$tracks = array();
				foreach ( $ids as $pid ) {
					$t = obapi_track_post( $pid );
					if ( '' !== $t['url'] ) {
						$tracks[] = $t;
					}
				}
				$data = array( 'tracks' => $tracks, 'genres' => get_terms( array( 'taxonomy' => 'obs_genre', 'fields' => 'names', 'hide_empty' => false ) ) );
				set_transient( 'obapi_catalog_v3', $data, 10 * MINUTE_IN_SECONDS );
			}
			$hidden = (array) get_option( 'obapi_hidden_albums', array() );
			if ( $hidden ) {
				$data['tracks'] = array_values( array_filter( $data['tracks'], function ( $t ) use ( $hidden ) {
					return ! in_array( $t['album'], $hidden, true );
				} ) );
			}
			if ( ! $logged ) {
				foreach ( $data['tracks'] as $i => $t ) {
					$data['tracks'][ $i ]['url'] = '';
				}
			}
			$data['locked'] = ! $logged;
			$resp = new WP_REST_Response( $data, 200 );
			$resp->header( 'Cache-Control', $logged ? 'no-store' : 'public, max-age=120' );
			return $resp;
		},
	) );
} );

add_action( 'save_post', function () {
	delete_transient( 'obapi_catalog_v3' );
} );


/* ---------- Weitere Radiosender, im WordPress-Menü "App-Radiosender" pflegbar ---------- */
add_action( 'init', function () {
	register_post_type( 'obapp_station', array(
		'labels'       => array( 'name' => 'App-Radiosender', 'singular_name' => 'Radiosender', 'add_new' => 'Sender hinzufügen', 'add_new_item' => 'Radiosender hinzufügen', 'edit_item' => 'Radiosender bearbeiten', 'menu_name' => 'App-Radiosender' ),
		'public'       => false,
		'show_ui'      => true,
		'show_in_rest' => false,
		'menu_icon'    => 'dashicons-microphone',
		'supports'     => array( 'title', 'thumbnail', 'page-attributes' ),
	) );
} );

add_action( 'add_meta_boxes', function () {
	add_meta_box( 'obapp_station', 'Sender-Daten', function ( $post ) {
		wp_nonce_field( 'obapp_station', 'obapp_station_n' );
		$u = (string) get_post_meta( $post->ID, '_obapp_stream', true );
		$d = (string) get_post_meta( $post->ID, '_obapp_desc', true );
		echo '<p><label><strong>Stream-Adresse (https)</strong><br><input type="url" name="obapp_stream" value="' . esc_attr( $u ) . '" style="width:100%" placeholder="https://…/stream.mp3"></label></p>';
		echo '<p><label><strong>Kurzbeschreibung (z. B. Genre, Stadt)</strong><br><input type="text" name="obapp_desc" value="' . esc_attr( $d ) . '" style="width:100%"></label></p>';
		echo '<p>Das Logo des Senders setzt du rechts als „Beitragsbild“. Die Reihenfolge steuerst du über „Reihenfolge“ (Attribute).</p>';
	}, 'obapp_station', 'normal', 'high' );
} );

add_action( 'save_post_obapp_station', function ( $id ) {
	if ( ! isset( $_POST['obapp_station_n'] ) || ! wp_verify_nonce( $_POST['obapp_station_n'], 'obapp_station' ) || ! current_user_can( 'edit_post', $id ) ) {
		return;
	}
	update_post_meta( $id, '_obapp_stream', esc_url_raw( trim( (string) ( $_POST['obapp_stream'] ?? '' ) ) ) );
	update_post_meta( $id, '_obapp_desc', sanitize_text_field( (string) ( $_POST['obapp_desc'] ?? '' ) ) );
} );

add_action( 'rest_api_init', function () {
	register_rest_route( 'oneberlin-app/v1', '/stations', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function () {
			$out = array();
			foreach ( get_posts( array( 'post_type' => 'obapp_station', 'post_status' => 'publish', 'posts_per_page' => 100, 'orderby' => 'menu_order title', 'order' => 'ASC' ) ) as $p ) {
				$u = (string) get_post_meta( $p->ID, '_obapp_stream', true );
				if ( 0 !== strpos( $u, 'https://' ) ) {
					continue;
				}
				$t = get_post_thumbnail_id( $p->ID );
				$out[] = array(
					'id'     => $p->ID,
					'name'   => html_entity_decode( get_the_title( $p ), ENT_QUOTES, 'UTF-8' ),
					'stream' => $u,
					'desc'   => (string) get_post_meta( $p->ID, '_obapp_desc', true ),
					'logo'   => $t ? (string) wp_get_attachment_image_url( $t, 'medium' ) : '',
				);
			}
			$resp = new WP_REST_Response( $out, 200 );
			$resp->header( 'Cache-Control', 'public, max-age=60' );
			return $resp;
		},
	) );
} );

/* ---------- Einstellungen: welche Alben in der App erscheinen ---------- */
add_action( 'admin_menu', function () {
	add_options_page( 'OneStream App', 'OneStream App', 'manage_options', 'obapi-albums', function () {
		global $wpdb;
		if ( isset( $_POST['obapi_n'] ) && wp_verify_nonce( $_POST['obapi_n'], 'obapi_albums' ) && current_user_can( 'manage_options' ) ) {
			$show = isset( $_POST['show'] ) ? array_map( 'sanitize_text_field', wp_unslash( (array) $_POST['show'] ) ) : array();
			$all  = isset( $_POST['all'] ) ? array_map( 'sanitize_text_field', wp_unslash( (array) $_POST['all'] ) ) : array();
			update_option( 'obapi_hidden_albums', array_values( array_diff( $all, $show ) ) );
			delete_transient( 'obapi_catalog_v3' );
			echo '<div class="updated"><p>Gespeichert.</p></div>';
		}
		$hidden = (array) get_option( 'obapi_hidden_albums', array() );
		$albums = $wpdb->get_col( "SELECT DISTINCT meta_value FROM {$wpdb->postmeta} pm JOIN {$wpdb->posts} p ON p.ID = pm.post_id WHERE pm.meta_key = '_obs_album' AND pm.meta_value <> '' AND p.post_type = 'obs_track' AND p.post_status = 'publish' ORDER BY meta_value" );
		echo '<div class="wrap"><h1>OneStream App – Alben</h1><p>Nur angehakte Alben erscheinen in der App. Neue Alben sind automatisch angehakt.</p><form method="post">';
		wp_nonce_field( 'obapi_albums', 'obapi_n' );
		foreach ( $albums as $a ) {
			echo '<input type="hidden" name="all[]" value="' . esc_attr( $a ) . '"><p><label><input type="checkbox" name="show[]" value="' . esc_attr( $a ) . '"' . checked( ! in_array( $a, $hidden, true ), true, false ) . '> ' . esc_html( $a ) . '</label></p>';
		}
		echo '<p><button class="button button-primary">Speichern</button></p></form></div>';
	} );
} );

function obapi_secret() {
	return wp_salt( 'auth' ) . 'obapi';
}

function obapi_make_token( $uid ) {
	$exp = time() + 90 * DAY_IN_SECONDS;
	$sig = hash_hmac( 'sha256', $uid . '.' . $exp, obapi_secret() );
	return rtrim( strtr( base64_encode( $uid . '.' . $exp . '.' . $sig ), '+/', '-_' ), '=' );
}

function obapi_auth( WP_REST_Request $r ) {
	$h = $r->get_header( 'authorization' );
	if ( ! $h || ! preg_match( '/^Bearer\s+(\S+)$/i', $h, $m ) ) {
		return 0;
	}
	$raw = base64_decode( strtr( $m[1], '-_', '+/' ) );
	$p   = $raw ? explode( '.', $raw ) : array();
	if ( 3 !== count( $p ) || (int) $p[1] < time() ) {
		return 0;
	}
	return hash_equals( hash_hmac( 'sha256', $p[0] . '.' . $p[1], obapi_secret() ), $p[2] ) ? (int) $p[0] : 0;
}

/** Hörer-Stufe: premium oder free. Sucht in den Konto-Daten nach einer Premium-Kennzeichnung. */
function obapi_plan( $uid ) {
	foreach ( get_user_meta( $uid ) as $k => $v ) {
		if ( preg_match( '/(plan|premium|abo|tier|stufe)/i', $k ) && isset( $v[0] ) && preg_match( '/premium/i', (string) $v[0] ) ) {
			return 'premium';
		}
	}
	return 'free';
}
